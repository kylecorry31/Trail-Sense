package com.kylecorry.trail_sense.main

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.Menu
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.get
import androidx.core.view.isVisible
import androidx.core.view.size
import androidx.core.view.updateLayoutParams
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import com.google.android.material.navigation.NavigationBarView
import com.google.android.material.textfield.TextInputEditText
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.system.Screen
import com.kylecorry.andromeda.core.tryOrLog
import com.kylecorry.andromeda.core.tryOrNothing
import com.kylecorry.andromeda.fragments.AndromedaActivity
import com.kylecorry.andromeda.fragments.AndromedaFragment
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.andromeda.permissions.Permissions
import com.kylecorry.luna.concurrency.onMain
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.ActivityMainBinding
import com.kylecorry.trail_sense.main.errors.ExceptionHandler
import com.kylecorry.trail_sense.main.errors.SafeMode
import com.kylecorry.trail_sense.main.errors.TrailSenseExceptionHandler
import com.kylecorry.trail_sense.main.theme.ThemeProvider
import com.kylecorry.trail_sense.main.theme.applyNightModeFilter
import com.kylecorry.trail_sense.onboarding.OnboardingActivity
import com.kylecorry.trail_sense.receivers.RestartServicesCommand
import com.kylecorry.trail_sense.shared.CustomUiUtils.isDarkThemeOn
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.commands.ComposedCommand
import com.kylecorry.trail_sense.shared.extensions.findNavController
import com.kylecorry.trail_sense.shared.navigation.NavigationUtils.setupWithNavController
import com.kylecorry.trail_sense.shared.permissions.IsNotificationPermissionRequired
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.shared.views.ErrorBannerView
import com.kylecorry.trail_sense.shared.volume.VolumeAction
import com.kylecorry.trail_sense.tools.battery.BatteryToolRegistration
import com.kylecorry.trail_sense.tools.battery.infrastructure.commands.PowerSavingModeAlertCommand
import com.kylecorry.trail_sense.tools.flashlight.infrastructure.FlashlightSubsystem
import com.kylecorry.trail_sense.tools.pedometer.infrastructure.subsystem.PedometerSubsystem
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolVolumeActionPriority
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.tools.quickactions.QuickActionBottomSheet
import com.kylecorry.trail_sense.tools.tools.quickactions.QuickActionHoldMenu

class MainActivity : AndromedaActivity() {

    var isRunning = false
        private set

    private var _binding: ActivityMainBinding? = null
    private val binding: ActivityMainBinding
        get() = _binding!!

    private val navController: NavController?
        get() = findNavController()

    val errorBanner: ErrorBannerView
        get() = binding.errorBanner

    private val userPrefs = getAppService<UserPreferences>()
    private val cache by lazy { PreferencesSubsystem.getInstance(this).preferences }

    private val themeProvider = ThemeProvider()

    private var statusBarInset = 0
    private var toolExtendsUnderStatusBar = false
    val extendsUnderStatusBar: Boolean
        get() = toolExtendsUnderStatusBar && _binding?.errorBanner?.isVisible != true

    private var appInitialized = false
    private var isOnboarding = false

    private var isKeyboardVisible = false
    private var quickActionHoldMenu: QuickActionHoldMenu? = null
    private val quickActionSheet: QuickActionBottomSheet?
        get() = supportFragmentManager.findFragmentByTag(QUICK_ACTION_SHEET_TAG) as? QuickActionBottomSheet


    override fun attachBaseContext(newBase: Context) {
        // WHY: Applying the theme before attach clears stale colors after a theme change; dynamic colors need onCreate
        setColorTheme(themeProvider.getColorTheme(), false)
        super.attachBaseContext(newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ExceptionHandler.initialize(this)

        updateTheme()

        val isBlackTheme =
            userPrefs.theme == UserPreferences.Theme.Black
                    || userPrefs.theme == UserPreferences.Theme.Night
                    || (isDarkThemeOn() && userPrefs.theme == UserPreferences.Theme.SystemBlack)

        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        if (cache.getBoolean(getString(R.string.pref_onboarding_completed)) != true) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            // WHY: Calling finish() here crashes some devices, so it is deferred to onStart()
            isOnboarding = true
            return
        }

        Screen.setAllowScreenshots(window, !userPrefs.privacy.isScreenshotProtectionOn)

        _binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(_binding?.root)

        if (isBlackTheme) {
            window.decorView.rootView.setBackgroundColor(Color.BLACK)
            binding.bottomNavigation.setBackgroundColor(Color.BLACK)
            binding.quickActionsHandle.backgroundTintList = ColorStateList.valueOf(Color.BLACK)
        }

        binding.colorFilter.applyNightModeFilter()

        updateFullscreenMode()
        bindLayoutInsets()

        val holdMenu = QuickActionHoldMenu(this, binding.bottomNavigation)
        quickActionHoldMenu = holdMenu
        binding.bottomNavigation.touchListener = holdMenu::onBottomNavigationTouch
        binding.bottomNavigation.itemLongClickListener = View.OnLongClickListener { tab ->
            holdMenu.show(tab)
            true
        }
        binding.bottomNavigation.swipeUpListener = { openQuickActions() }
        binding.quickActionsHandle.viewBelow = binding.bottomNavigation
        binding.quickActionsHandle.setOnClickListener { openQuickActions() }
    }

    override fun onDestroy() {
        super.onDestroy()
        quickActionHoldMenu?.close()
        quickActionHoldMenu = null
        _binding = null
    }

    private fun updateBottomNavSelection() {
        val currentNavId = navController?.currentDestination?.id
        val tools = Tools.getTools(this)
        val selectedTool = tools.firstOrNull { it.isOpen(currentNavId ?: 0) }
        val idToSelect = if (selectedTool != null) {
            val isToolPinnedToNav =
                binding.bottomNavigation.menu.findItem(selectedTool.navAction) != null
            if (isToolPinnedToNav) {
                selectedTool.navAction
            } else {
                R.id.action_experimental_tools
            }
        } else {
            R.id.action_experimental_tools
        }

        binding.bottomNavigation.menu.findItem(idToSelect)?.isChecked = true

        toolExtendsUnderStatusBar = userPrefs.extendToolsUnderStatusBar &&
                selectedTool?.extendsUnderStatusBar(currentNavId ?: 0) == true
        updateStatusBarInset()

        lastKnownFragment = getFragment()?.javaClass?.simpleName
    }

    fun changeBottomNavLabelsVisibility(useCompactMode: Boolean) {
        userPrefs.useCompactMode = useCompactMode
        setBottomNavLabelsVisibility()
    }

    fun showAllBottomNavLabels(useBottomNavLabels: Boolean) {
        userPrefs.useShowAllBottomNavigationLabels = useBottomNavLabels
        setBottomNavLabelsVisibility()
    }

    private fun setBottomNavLabelsVisibility() {
        binding.bottomNavigation.apply {
            if (userPrefs.useCompactMode) {
                contentHeight = Resources.dp(context, 55f).toInt()
                labelVisibilityMode = NavigationBarView.LABEL_VISIBILITY_UNLABELED
            } else {
                contentHeight = null
                if (userPrefs.useShowAllBottomNavigationLabels) {
                    labelVisibilityMode = NavigationBarView.LABEL_VISIBILITY_LABELED
                } else {
                    labelVisibilityMode = NavigationBarView.LABEL_VISIBILITY_AUTO
                }

            }
        }
    }

    private fun bindLayoutInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, windowInsets ->
            val insets =
                windowInsets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime())
            statusBarInset = insets.top
            v.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                leftMargin = insets.left
                rightMargin = insets.right
                bottomMargin = (ime.bottom - binding.bottomNavigation.height).coerceAtLeast(0)
            }
            isKeyboardVisible = windowInsets.isVisible(WindowInsetsCompat.Type.ime())
            updateQuickActionsHandle()
            applyStatusBarInset()
            windowInsets
        }
        binding.errorBanner.onVisibilityChange = ::updateStatusBarInset
    }

    private fun updateQuickActionsHandle() {
        binding.quickActionsHandle.isVisible = binding.bottomNavigation.isMenuEnabled && !isKeyboardVisible
    }

    private fun updateStatusBarInset() {
        val binding = _binding ?: return
        applyStatusBarInset()
        // WHY: Screens already showing must re-read whether they apply the status bar inset
        ViewCompat.requestApplyInsets(binding.root)
    }

    private fun applyStatusBarInset() {
        val binding = _binding ?: return
        binding.root.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = if (extendsUnderStatusBar) 0 else statusBarInset
        }
    }

    private fun updateTheme() {
        val mode = themeProvider.getColorTheme()
        setColorTheme(mode, userPrefs.useDynamicColors)
    }

    fun reloadTheme() {
        updateTheme()
        updateFullscreenMode()
        recreate()
    }

    override fun onStart() {
        super.onStart()

        if (isOnboarding) {
            finish()
            return
        }

        if (!appInitialized && _binding != null) {
            appInitialized = true
            updateBottomNavigation()

            navController?.addOnDestinationChangedListener { _, _, _ ->
                closeQuickActions()
                updateBottomNavSelection()
            }

            val permissions = mutableListOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            if (IsNotificationPermissionRequired().isSatisfiedBy(this)) {
                permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            val previousPermissionStatus = permissions.map {
                Permissions.hasPermission(this, it)
            }
            requestPermissions(permissions) {
                val currentPermissionStatus = permissions.map {
                    Permissions.hasPermission(this, it)
                }
                val permissionsChanged =
                    previousPermissionStatus.zip(currentPermissionStatus).any { it.first != it.second }
                startApp(permissionsChanged)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isRunning = true
        inBackground { updateAllWidgets() }
        updateDeviceSurfaceRotation()
        FlashlightSubsystem.getInstance(this).startSystemMonitor()
        PedometerSubsystem.getInstance(this).recalculateState()
        Tools.subscribe(
            BatteryToolRegistration.BROADCAST_POWER_SAVING_MODE_ENABLED,
            ::onPowerSavingModeChanged
        )
        Tools.subscribe(
            BatteryToolRegistration.BROADCAST_POWER_SAVING_MODE_DISABLED,
            ::onPowerSavingModeChanged
        )
    }

    override fun onPause() {
        super.onPause()
        isRunning = false
        FlashlightSubsystem.getInstance(this).stopSystemMonitor()
        Tools.unsubscribe(
            BatteryToolRegistration.BROADCAST_POWER_SAVING_MODE_ENABLED,
            ::onPowerSavingModeChanged
        )
        Tools.unsubscribe(
            BatteryToolRegistration.BROADCAST_POWER_SAVING_MODE_DISABLED,
            ::onPowerSavingModeChanged
        )
    }

    private fun startApp(shouldReloadNavigation: Boolean) {
        errorBanner.dismissAll()

        if (shouldReloadNavigation) {
            navController?.navigate(
                binding.bottomNavigation.selectedItemId,
                null,
                NavOptions.Builder().setPopUpTo(
                    navController?.currentDestination?.id ?: R.id.action_experimental_tools, true
                ).build()
            )
        }

        ComposedCommand(
            ShowDisclaimerCommand(this),
            PowerSavingModeAlertCommand(this),
            RestartServicesCommand(this, false),
            NotifyForkPoliciesCommand(this)
        ).execute()

        if (!Tools.isToolAvailable(this, Tools.WEATHER)) {
            val item = binding.bottomNavigation.menu.findItem(R.id.action_weather)
            item?.isVisible = false
        }

        handleIntentAction(intent)

        if (SafeMode.isEnabled()) {
            Alerts.toast(
                this,
                getString(R.string.safe_mode_toast),
                false
            )
        }
    }

    private fun handleIntentAction(intent: Intent) {
        if (intent.action == TrailSenseExceptionHandler.ACTION_TOOL_ERROR) {
            val toolId = intent.getLongExtra(TrailSenseExceptionHandler.EXTRA_TOOL_ID, 0L)
            val error = intent.getStringExtra(TrailSenseExceptionHandler.EXTRA_ERROR) ?: ""
            navController?.navigate(
                R.id.fragmentToolErrorHandler,
                Bundle().apply {
                    putLong("tool_id", toolId)
                    putString("error", error)
                }
            )
            return
        }

        if (intent.action == "com.kylecorry.trail_sense.OPEN_TOOL") {
            val toolId = intent.getLongExtra("tool_id", -1)
            val tool = Tools.getTool(this, toolId)
            if (tool != null) {
                if (navController?.currentDestination?.id != tool.navAction) {
                    navController?.navigate(tool.navAction)
                }
                binding.bottomNavigation.selectedItemId = tool.navAction
            }
            return
        }

        val tools = Tools.getTools(this)
        tools.forEach { tool ->
            tool.intentHandlers.forEach { handler ->
                if (handler.handle(this, intent)) {
                    return
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        intent ?: return
        setIntent(intent)
        handleIntentAction(intent)
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        val binding = _binding ?: return
        binding.bottomNavigation.selectedItemId = savedInstanceState.getInt(
            "page",
            binding.bottomNavigation.menu[0].itemId
        )
        if (savedInstanceState.containsKey("navigation")) {
            tryOrNothing {
                val bundle = savedInstanceState.getBundle("navigation_arguments")
                navController?.navigate(savedInstanceState.getInt("navigation"), bundle)
            }
        }
        if (savedInstanceState.containsKey(QUICK_ACTION_SHEET_TAB)) {
            // WHY: The navigation above is asynchronous, and the sheet needs the screen it opens
            binding.root.post {
                openQuickActions(savedInstanceState.getInt(QUICK_ACTION_SHEET_TAB))
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val binding = _binding ?: return
        quickActionSheet?.let { outState.putInt(QUICK_ACTION_SHEET_TAB, it.selectedTab) }
        tryOrLog {
            outState.putInt("page", binding.bottomNavigation.selectedItemId)
            navController?.currentBackStackEntry?.arguments?.let {
                outState.putBundle("navigation_arguments", it)
            }
            navController?.currentDestination?.id?.let {
                outState.putInt("navigation", it)
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            return onVolumePressed(isVolumeUp = false, isButtonPressed = true)
        } else if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            return onVolumePressed(isVolumeUp = true, isButtonPressed = true)
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            return onVolumePressed(isVolumeUp = false, isButtonPressed = false)
        } else if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            return onVolumePressed(isVolumeUp = true, isButtonPressed = false)
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun getVolumeAction(): VolumeAction? {
        val navigationId = navController?.currentDestination?.id
        val fragment = getFragment() as? AndromedaFragment ?: return null
        val tools = Tools.getTools(this)


        val highPriorityAction = tools.flatMap { tool ->
            tool.volumeActions.filter {
                it.priority == ToolVolumeActionPriority.High && it.isActive(
                    this,
                    tool.isOpen(navigationId ?: 0),
                    fragment
                )
            }
        }.firstOrNull()

        if (highPriorityAction != null) {
            return highPriorityAction.create(fragment)
        }

        val activeAction =
            tools.firstOrNull { it.isOpen(navigationId ?: 0) }?.volumeActions?.firstOrNull {
                it.isActive(this, true, fragment)
            }

        if (activeAction != null) {
            return activeAction.create(fragment)
        }

        val normalPriorityAction = tools.flatMap { tool ->
            tool.volumeActions.filter {
                it.priority == ToolVolumeActionPriority.Normal && it.isActive(
                    this,
                    tool.isOpen(navigationId ?: 0),
                    fragment
                )
            }
        }.firstOrNull()

        return normalPriorityAction?.create?.invoke(fragment)
    }

    private fun onVolumePressed(isVolumeUp: Boolean, isButtonPressed: Boolean): Boolean {
        val action = getVolumeAction()

        if (action != null) {
            return if (isButtonPressed) {
                action.onButtonPress(isVolumeUp)
            } else {
                action.onButtonRelease(isVolumeUp)
            }
        }

        return false
    }

    fun updateBottomNavigation() {
        setBottomNavLabelsVisibility()

        val bottomNavTools = userPrefs.bottomNavigationTools

        val tools = Tools.getTools(this)
        binding.bottomNavigation.menu.clear()
        bottomNavTools.forEachIndexed { index, toolId ->
            val toolItem = tools.firstOrNull { it.id == toolId } ?: return@forEachIndexed
            binding.bottomNavigation.menu.add(
                Menu.NONE,
                toolItem.navAction,
                index,
                toolItem.name
            ).setIcon(toolItem.icon)
        }

        binding.bottomNavigation.menu.add(
            Menu.NONE,
            R.id.action_experimental_tools,
            bottomNavTools.size,
            getString(R.string.tools)
        ).setIcon(R.drawable.apps)
            .setOnMenuItemClickListener {
                if (navController?.currentDestination?.id == R.id.action_experimental_tools) {
                    val searchinput = findViewById<TextInputEditText>(R.id.search_view_edit_text)
                    if (searchinput?.requestFocus() == true) {
                        WindowCompat.getInsetsController(window, searchinput)
                            .show(WindowInsetsCompat.Type.ime())
                        return@setOnMenuItemClickListener true
                    }
                }
                false
            }

        val initialItem = if (SafeMode.isEnabled()) {
            tools.first { it.id == Tools.SETTINGS }.navAction
        } else {
            binding.bottomNavigation.menu[0].itemId
        }

        effect("navGraph") {
            initializeNavGraph(initialItem)
        }
        navController?.let { binding.bottomNavigation.setupWithNavController(it, false) }

        updateBottomNavSelection()
    }

    private fun initializeNavGraph(startDestination: Int) {
        val nav = navController ?: return
        val navGraph = nav.navInflater.inflate(R.navigation.nav_graph)
        navGraph.setStartDestination(startDestination)
        nav.graph = navGraph
    }

    private suspend fun onPowerSavingModeChanged(data: Bundle) = onMain {
        recreate()
    }

    private fun updateAllWidgets() {
        Tools.getTools(this).flatMap { it.widgets }.forEach {
            Tools.triggerWidgetUpdate(this, it.id)
        }
    }

    @Suppress("DEPRECATION")
    private fun updateDeviceSurfaceRotation() {
        deviceSurfaceRotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display?.rotation ?: windowManager.defaultDisplay.rotation
        } else {
            windowManager.defaultDisplay.rotation
        }
    }

    fun openQuickActions(tab: Int = QuickActionBottomSheet.TAB_QUICK_ACTIONS) {
        val openSheet = quickActionSheet
        if (openSheet != null) {
            openSheet.selectTab(tab)
            return
        }

        if (getFragment() == null) {
            Alerts.toast(this, getString(R.string.quick_actions_are_unavailable))
            return
        }

        if (!supportFragmentManager.isStateSaved) {
            QuickActionBottomSheet.create(tab).showNow(supportFragmentManager, QUICK_ACTION_SHEET_TAG)
        }
    }

    fun openWidgets() {
        openQuickActions(QuickActionBottomSheet.TAB_WIDGETS)
    }

    private fun closeQuickActions() {
        quickActionHoldMenu?.close()
        quickActionSheet?.dismissAllowingStateLoss()
    }

    fun setBottomNavigationEnabled(isEnabled: Boolean) {
        if (isEnabled) {
            binding.bottomNavigation.enable()
        } else {
            binding.bottomNavigation.disable()
        }
        updateQuickActionsHandle()
    }

    private fun updateFullscreenMode() {
        val isNightMode = userPrefs.theme == UserPreferences.Theme.Night
        val shouldBeFullscreen = isNightMode && userPrefs.nightModeFullscreen

        val windowInsetsController = WindowInsetsControllerCompat(window, window.decorView)

        if (shouldBeFullscreen) {
            windowInsetsController.hide(WindowInsetsCompat.Type.systemBars())
            windowInsetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            windowInsetsController.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    companion object {

        private const val QUICK_ACTION_SHEET_TAG = "quick_action_sheet"
        private const val QUICK_ACTION_SHEET_TAB = "quick_action_sheet_tab"

        var deviceSurfaceRotation: Int = Surface.ROTATION_90
            private set

        var lastKnownFragment: String? = null

        fun intent(context: Context): Intent {
            return Intent(context, MainActivity::class.java)
        }

        fun openToolIntent(context: Context, toolId: Long): Intent {
            val tool = Tools.getTool(context, toolId)!!
            return Intent(context, MainActivity::class.java).apply {
                this.action = "com.kylecorry.trail_sense.OPEN_TOOL"
                this.putExtra("tool_id", tool.id)
            }
        }

        fun pendingIntent(context: Context): PendingIntent {
            return PendingIntent.getActivity(
                context,
                27383254,
                intent(context),
                PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }

}

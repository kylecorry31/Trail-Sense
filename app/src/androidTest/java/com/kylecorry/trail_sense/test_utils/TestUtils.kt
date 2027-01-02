package com.kylecorry.trail_sense.test_utils

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.core.content.getSystemService
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.work.testing.WorkManagerTestInitHelper
import com.kylecorry.andromeda.permissions.Permissions
import com.kylecorry.andromeda.permissions.SpecialPermission
import com.kylecorry.andromeda.torch.TorchStateChangedTopic
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.MainActivity
import com.kylecorry.trail_sense.main.TrailSenseApplicationInitializer
import com.kylecorry.trail_sense.settings.migrations.PreferenceMigrator
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.extensions.findNavController
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.shared.sensors.gps.GPSAccuracyFilter
import com.kylecorry.trail_sense.shared.sensors.gps.GPSLocationSource
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.click
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.packageName
import com.kylecorry.trail_sense.test_utils.views.TestView
import com.kylecorry.trail_sense.test_utils.views.childWithIndex
import com.kylecorry.trail_sense.test_utils.views.click
import com.kylecorry.trail_sense.test_utils.views.input
import com.kylecorry.trail_sense.test_utils.views.longClick
import com.kylecorry.trail_sense.test_utils.views.view
import com.kylecorry.trail_sense.test_utils.views.viewWithText
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import org.junit.Assert.assertTrue
import org.junit.rules.TestRule

object TestUtils {

    var inUseCameraIds: List<String> = emptyList()
        private set

    var isTorchOn: Boolean = false
        private set

    private var cameraAvailabilityCallback = object : CameraManager.AvailabilityCallback() {
        override fun onCameraAvailable(cameraId: String) {
            inUseCameraIds = inUseCameraIds.filter { it != cameraId }
        }

        override fun onCameraUnavailable(cameraId: String) {
            inUseCameraIds = inUseCameraIds + cameraId
        }
    }

    private var torchTopic: TorchStateChangedTopic? = null

    val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    val device: UiDevice
        get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    fun mute(): Int {
        val audioManager =
            context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        val currentVolume = audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
        audioManager.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 0, 0)
        return currentVolume
    }

    fun unmute(volume: Int) {
        val audioManager =
            context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        audioManager.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, volume, 0)
    }

    fun isPlayingMusic(): Boolean {
        val audioManager =
            context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        return audioManager.isMusicActive
    }

    // WHY: UiAutomator can report a closing dialog as gone while it still receives key presses
    fun waitForAppFocus() {
        waitFor {
            var hasFocus = false
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                hasFocus = ActivityLifecycleMonitorRegistry.getInstance()
                    .getActivitiesInStage(Stage.RESUMED)
                    .any { it.hasWindowFocus() }
            }
            assertTrue("The app does not have focus", hasFocus)
        }
    }

    fun back(requireSuccess: Boolean = true) {
        if (requireSuccess) {
            assertTrue(device.pressBack())
        } else {
            device.pressBack()
        }
    }

    fun backIfPossible() {
        back(requireSuccess = false)
    }

    fun closeKeyboard() {
        val isKeyboardOpen = device.executeShellCommand("dumpsys input_method")
            .contains("mInputShown=true")
        if (isKeyboardOpen) {
            backIfPossible()
        }
    }

    fun rawResourceText(@RawRes id: Int): String {
        return context.resources.openRawResource(id).bufferedReader().use { it.readText() }
    }

    fun getString(@StringRes id: Int, vararg args: Any): String {
        return context.getString(id, *args)
    }

    fun setWaitForIdleTimeout(timeout: Long = 10) {
        Configurator.getInstance().setWaitForIdleTimeout(timeout)
    }

    fun listenForCameraUsage() {
        val manager = context.getSystemService<CameraManager>()
        manager?.registerAvailabilityCallback(
            cameraAvailabilityCallback,
            Handler(Looper.getMainLooper())
        )
    }

    fun stopListeningForCameraUsage() {
        val manager = context.getSystemService<CameraManager>()
        manager?.unregisterAvailabilityCallback(cameraAvailabilityCallback)
    }

    fun listenForTorchUsage() {
        torchTopic = TorchStateChangedTopic(context)
        torchTopic?.subscribe(this::onTorchStateChanged)
    }

    fun stopListeningForTorchUsage() {
        torchTopic?.unsubscribe(this::onTorchStateChanged)
        torchTopic = null
    }

    fun not(action: () -> Unit) {
        try {
            action()
        } catch (e: Throwable) {
            return
        }
        throw Exception("Expected exception")
    }

    fun setupApplication() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        TestData.clear()
        TrailSenseApplicationInitializer.initialize(context)
        setupDefaultPreferences()
    }

    fun setLocationOverride(coordinate: Coordinate) {
        val prefs = UserPreferences(context)
        prefs.gps.locationSource = GPSLocationSource.Manual
        prefs.gps.locationOverride = coordinate
    }

    fun runShellCommand(command: String) {
        device.executeShellCommand(command)
    }

    fun clearAppData(packageName: String) {
        runShellCommand("pm clear $packageName")
    }

    fun grantPermission(packageName: String, permission: String) {
        runShellCommand("pm grant $packageName $permission")
    }

    fun closeApp(packageName: String) {
        runShellCommand("am force-stop $packageName")
    }

    fun finishCurrentActivity() {
        // MainActivity is stopped when another app (ex. system settings) is on top. Its task still
        // needs to be removed, otherwise the system removes it later and kills the next test's process.
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val monitor = ActivityLifecycleMonitorRegistry.getInstance()
            Stage.entries
                .filter { it != Stage.DESTROYED }
                .flatMap { monitor.getActivitiesInStage(it) }
                .filterIsInstance<MainActivity>()
                .firstOrNull()
                ?.finishAndRemoveTask()
        }
    }

    fun recreateCurrentActivity() {
        // ActivityScenario.recreate waits for the main thread to be idle, which can take over a
        // minute while a screen is constantly updating (ex. the sighting compass)
        val original = checkNotNull(getResumedActivity())
        onMain { original.recreate() }
        waitFor {
            val current = getResumedActivity()
            check(current != null && current !== original)
        }
    }

    private fun getResumedActivity(): MainActivity? {
        var activity: MainActivity? = null
        onMain {
            activity = ActivityLifecycleMonitorRegistry.getInstance()
                .getActivitiesInStage(Stage.RESUMED)
                .filterIsInstance<MainActivity>()
                .firstOrNull()
        }
        return activity
    }

    fun launchApp(packageName: String) {
        val packageManager = context.packageManager
        var intent = packageManager.getLaunchIntentForPackage(packageName)
        if (intent == null) {
            intent = packageManager.getLeanbackLaunchIntentForPackage(packageName)
        }
        if (intent == null) {
            intent = Intent(Intent.ACTION_MAIN).apply { setPackage(packageName) }
            val resolveInfo = packageManager.resolveActivity(intent, 0)
            if (resolveInfo != null && resolveInfo.activityInfo != null) {
                intent.setComponent(
                    ComponentName(
                        resolveInfo.activityInfo.packageName,
                        resolveInfo.activityInfo.name,
                    )
                )
            }
        }
        context.startActivity(intent)
    }

    fun startWithTool(
        toolId: Long,
        onActivityCallback: (activity: MainActivity) -> Unit = {}
    ): ActivityScenario<MainActivity> {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            onActivityCallback(activity)
            if (toolId == 0L) {
                activity.findNavController()!!.navigate(R.id.action_experimental_tools)
            } else {
                val tool = Tools.getTool(context, toolId)
                tool?.let {
                    activity.findNavController()!!.navigate(tool.navAction)
                }
            }
        }
        return scenario
    }

    fun onMain(action: () -> Unit) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(action)
    }

    fun openQuickActions() {
        // A long press right after launch can be ignored, so retry the press itself
        waitFor(15000) {
            val isOpen = runCatching {
                view(R.id.quick_actions_sheet, packageName = packageName)
            }.isSuccess
            if (!isOpen) {
                view(R.id.bottom_navigation, packageName = packageName).longClick()
            }
            waitFor(2000) {
                view(R.id.quick_actions_sheet, packageName = packageName)
            }
        }
    }

    fun closeQuickActions() {
        click(R.id.close_button)
    }

    fun mainPermissionsGranted(): TestRule {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        return GrantPermissionRule.grant(*permissions.toTypedArray())
    }

    fun allPermissionsGranted(): TestRule {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.CAMERA
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            permissions.add(Manifest.permission.ACTIVITY_RECOGNITION)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        return GrantPermissionRule.grant(*permissions.toTypedArray())
    }

    fun setupDefaultPreferences() {
        val prefs = PreferencesSubsystem.getInstance(context).preferences
        prefs.clear()

        val migrator = PreferenceMigrator.getInstance()
        migrator.migrate(context)

        prefs.putString(context.getString(R.string.pref_distance_units), "feet_miles")
        prefs.putString(context.getString(R.string.pref_weight_units), "lbs")
        prefs.putBoolean(context.getString(R.string.pref_use_24_hour), false)
        prefs.putBoolean(context.getString(R.string.pref_onboarding_completed), true)
        prefs.putBoolean(context.getString(R.string.pref_main_disclaimer_shown_key), true)
        prefs.putBoolean(context.getString(R.string.pref_cliff_height_enabled), true)
        prefs.putString(context.getString(R.string.pref_altimeter_calibration_mode), "gps")
        prefs.putInt(context.getString(R.string.pref_altimeter_accuracy), 1)
        val userPrefs = UserPreferences(context)
        userPrefs.gps.accuracyFilter = GPSAccuracyFilter.None
        // The settings tool is the fastest to get to idle, which allows the tests to run faster
        userPrefs.bottomNavigationTools = listOf(Tools.SETTINGS)
        userPrefs.useCompactMode = true
        userPrefs.navigation.showNavigationOptions = false
    }

    fun waitForIdle() {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
    }

    fun <T> waitFor(durationMillis: Long = 5000, action: () -> T): T {
        var remaining = durationMillis
        var times = 0
        var lastException: Throwable? = null
        val startTime = System.currentTimeMillis()
        while (remaining > 0 || times == 0) {
            try {
                return action()
            } catch (e: Throwable) {
                lastException = e
            }
            remaining = durationMillis - (System.currentTimeMillis() - startTime)
            times++
        }
        if (lastException != null) {
            throw lastException
        }
        throw Exception("Timeout")
    }

    fun openNotificationShade() {
        device.openNotification()
    }

    fun closeNotificationShade() {
        device.swipe(0, device.displayHeight, 0, 0, 10)
    }

    fun matchesSelfOrChild(
        parent: UiObject2,
        depth: Int = 10,
        predicate: (obj: UiObject2) -> Boolean
    ): Boolean {
        if (depth == 0) {
            return false
        }

        if (predicate(parent)) {
            return true
        }

        for (child in parent.children) {
            if (matchesSelfOrChild(child, depth - 1, predicate)) {
                return true
            }
        }

        return false
    }

    fun getMatchingChild(
        parent: UiObject2,
        depth: Int = 10,
        predicate: (obj: UiObject2) -> Boolean
    ): UiObject2? {
        if (depth == 0) {
            return null
        }

        if (predicate(parent)) {
            return parent
        }

        for (child in parent.children) {
            val matchingChild = getMatchingChild(child, depth - 1, predicate)
            if (matchingChild != null) {
                return matchingChild
            }
        }

        return null
    }

    fun pickDate(year: Int, month: Int, day: Int, waitForClose: Boolean = true) {
        waitFor {
            view(
                com.google.android.material.R.id.mtrl_picker_header_toggle,
                packageName = packageName
            ).click()
        }

        waitFor {
            view(
                com.google.android.material.R.id.mtrl_picker_text_input_date,
                packageName = packageName
            )
                .childWithIndex(0)
                .childWithIndex(0)
                .input(
                    "${month.toString().padStart(2, '0')}/${
                        day.toString().padStart(2, '0')
                    }/${year}"
                )
        }

        // WHY: Gboard can open as a floating keypad over the OK button, which then receives the tap
        waitFor {
            closeKeyboard()
            viewWithText(android.R.string.ok).click()
        }

        if (waitForClose) {
            // The first OK tap can be swallowed while the text field is still validating.
            waitFor {
                val isOpen = runCatching {
                    view(
                        com.google.android.material.R.id.mtrl_picker_text_input_date,
                        packageName = packageName
                    )
                }.isSuccess
                if (isOpen) {
                    runCatching {
                        closeKeyboard()
                        viewWithText(android.R.string.ok).click()
                    }
                    throw IllegalStateException("Date picker is still open")
                }
            }
        }
    }

    fun pickTime(hour: Int, minute: Int, am: Boolean, waitForClose: Boolean = true) {
        waitFor {
            view(
                com.google.android.material.R.id.material_timepicker_mode_button,
                packageName = packageName
            ).click()
        }

        waitFor {
            view(
                com.google.android.material.R.id.material_hour_text_input,
                packageName = packageName
            ).click()
            view(
                com.google.android.material.R.id.material_hour_text_input,
                packageName = packageName
            )
                .childWithIndex(0)
                .childWithIndex(0)
                .childWithIndex(0)
                .input(
                    hour.toString()
                )
        }

        view(
            com.google.android.material.R.id.material_minute_text_input,
            packageName = packageName
        ).click()

        waitFor {
            view(
                com.google.android.material.R.id.material_minute_text_input,
                packageName = packageName
            )
                .childWithIndex(0)
                .childWithIndex(0)
                .childWithIndex(0)
                .input(
                    minute.toString()
                )
        }

        if (am) {
            view(
                com.google.android.material.R.id.material_clock_period_am_button,
                packageName = packageName
            ).click()
        } else {
            view(
                com.google.android.material.R.id.material_clock_period_pm_button,
                packageName = packageName
            ).click()
        }

        waitFor {
            viewWithText(android.R.string.ok).click()
        }

        if (waitForClose) {
            waitFor {
                not { viewWithText(android.R.string.ok) }
            }
        }
    }

    fun isCameraInUse(isBackFacing: Boolean? = null): Boolean {
        val manager = context.getSystemService<CameraManager>() ?: return false
        for (cameraId in inUseCameraIds) {
            val characteristics = manager.getCameraCharacteristics(cameraId)
            val facing = characteristics.get(CameraCharacteristics.LENS_FACING)
            if (facing == CameraCharacteristics.LENS_FACING_FRONT && (isBackFacing == null || !isBackFacing)) {
                return true
            }
            if (facing == CameraCharacteristics.LENS_FACING_BACK && (isBackFacing == null || isBackFacing)) {
                return true
            }
        }
        return false
    }

    fun clickListItemMenu(label: String, index: Int = 0) {
        click(com.kylecorry.andromeda.views.R.id.menu_btn, index = index)
        click(label)
    }

    fun clickListItemMenu(itemTitle: String, label: String) {
        waitFor { listItemMenu(itemTitle).click() }
        click(label)
    }

    private fun listItemMenu(itemTitle: String): TestView {
        val title = view(
            byResId(com.kylecorry.andromeda.views.R.id.title, packageName).text(itemTitle)
        ).uiObject
        // The closest parent of the title with a menu button is the list item
        var node = title.parent
        while (node != null) {
            val buttons = node.findObjects(
                byResId(com.kylecorry.andromeda.views.R.id.menu_btn, packageName)
            )
            if (buttons.size == 1) {
                return TestView(buttons[0])
            }
            if (buttons.size > 1) {
                break
            }
            node = node.parent
        }
        throw AssertionError("No menu found for the list item $itemTitle")
    }

    fun handleExactAlarmsDialog() {
        if (!Permissions.hasPermission(
                context,
                SpecialPermission.SCHEDULE_EXACT_ALARMS
            )
        ) {
            click("Cancel")
        }
    }

    private fun onTorchStateChanged(isOn: Boolean): Boolean {
        isTorchOn = isOn
        return true
    }
}

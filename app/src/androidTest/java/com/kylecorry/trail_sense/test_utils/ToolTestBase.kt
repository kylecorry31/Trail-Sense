package com.kylecorry.trail_sense.test_utils

import android.Manifest
import android.os.Build
import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.navigation.NavController
import androidx.test.core.app.ActivityScenario
import com.kylecorry.andromeda.core.tryOrNothing
import com.kylecorry.andromeda.torch.Torch
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.MainActivity
import com.kylecorry.trail_sense.shared.extensions.findNavController
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.click
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.delay
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.input
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.optional
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.scrollUntil
import com.kylecorry.trail_sense.test_utils.TestUtils.clearAppData
import com.kylecorry.trail_sense.test_utils.TestUtils.context
import com.kylecorry.trail_sense.test_utils.TestUtils.finishCurrentActivity
import com.kylecorry.trail_sense.test_utils.TestUtils.grantPermission
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.rules.TestWatcher
import org.junit.rules.Timeout
import org.junit.runner.Description
import java.util.TimeZone
import java.util.concurrent.TimeUnit

open class ToolTestBase(
    private val toolId: Long,
    private val locationOverride: Coordinate? = null
) {

    private val timeoutRule: Timeout = Timeout(5, TimeUnit.MINUTES)

    private val retryRule = RetryTestRule(maxRetryCount = 3)

    @get:Rule(order = -2)
    val retryWithTimeoutRule: RuleChain = RuleChain
        .outerRule(retryRule)
        .around(timeoutRule)

    @get:Rule
    val grantPermissionRule = TestUtils.allPermissionsGranted()

    @get:Rule
    val instantExec = InstantTaskExecutorRule()

    // Rules wrap @After, so the activity is closed here to keep it on screen for the failure screenshot
    @get:Rule(order = 0)
    val closeActivityRule = object : ExternalResource() {
        override fun after() {
            if (this@ToolTestBase::scenario.isInitialized) {
                finishCurrentActivity()
            }
        }
    }

    @get:Rule(order = 1)
    val screenshotRule = ScreenshotFailureRule()

    private var isManualLaunch = false

    @get:Rule(order = 2)
    val manualLaunchRule = object : TestWatcher() {
        override fun starting(description: Description) {
            isManualLaunch = description.getAnnotation(ManualLaunch::class.java) != null
        }
    }

    protected lateinit var scenario: ActivityScenario<MainActivity>
    protected lateinit var navController: NavController

    private var volume: Int = 0
    private var originalTimeZone: TimeZone? = null

    /**
     * Seed the app's data (paths, beacons, readings, etc.) before the tool is opened. Only called
     * when testing the in-process debug build, so it is not available for staging builds.
     */
    protected open fun seedData() {}

    /**
     * Open the tool, or reopen it with different data. The tool is closed while [beforeLaunch] runs so
     * background updates can't race with the seeded data.
     */
    protected fun relaunchTool(beforeLaunch: () -> Unit = {}) {
        finishCurrentActivity()
        TestData.clear()
        beforeLaunch()
        openTool()
    }

    private fun openTool() {
        scenario = TestUtils.startWithTool(toolId) {
            navController = it.findNavController()!!
        }
    }

    protected val isStagingBuild: Boolean
        get() = AutomationLibrary.packageName != null

    private fun grantBasicPermissions(packageName: String) {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.CAMERA,
            Manifest.permission.ACTIVITY_RECOGNITION
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        for (permission in permissions) {
            grantPermission(packageName, permission)
        }
    }

    @Before
    fun setUp() {
        val packageName = AutomationLibrary.packageName


        TestUtils.setWaitForIdleTimeout()
        if (packageName == null) {
            TestUtils.setupApplication()

            if (locationOverride != null) {
                TestUtils.setLocationOverride(locationOverride)
                // Expected times are for the pinned (US eastern) location, regardless of the device's zone
                originalTimeZone = TimeZone.getDefault()
                TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
            }

            seedData()
        }

        TestUtils.listenForCameraUsage()
        TestUtils.listenForTorchUsage()
        volume = TestUtils.mute()
        if (packageName == null) {
            if (!isManualLaunch) {
                openTool()
            }
        } else {
            clearAppData(packageName)
            grantBasicPermissions(packageName)
            TestUtils.launchApp(packageName)
            completeOnboarding()
            click(R.id.action_experimental_tools)
            openTool(toolId)
        }
    }

    private fun completeOnboarding() {
        click("Next")
        click("Next")
        click("Next")
        optional {
            click("Next", waitForTime = 200)
        }
        click("I Agree")
    }

    private fun openTool(id: Long) {
        val tool = Tools.getTool(context, id) ?: return
        input("Search", tool.name)
        scrollUntil { click(tool.name, index = 1) }
        delay(1000)
    }

    @After
    fun tearDown() {
        TestUtils.unmute(volume)
        TestUtils.stopListeningForCameraUsage()
        TestUtils.stopListeningForTorchUsage()
        tryOrNothing {
            if (TestUtils.isTorchOn) {
                Torch(context).off()
            }
        }
        originalTimeZone?.let { TimeZone.setDefault(it) }
    }
}

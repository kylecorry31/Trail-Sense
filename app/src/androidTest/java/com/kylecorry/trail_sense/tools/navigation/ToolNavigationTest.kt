package com.kylecorry.trail_sense.tools.navigation

import android.app.Notification
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.alerts.AlertMode
import com.kylecorry.trail_sense.shared.automations.AutomationRepo
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.tools.paths.domain.PathOwner
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.OPTIONAL_WAIT_FOR_TIMEOUT
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.any
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.click
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickLeftToolbarButton
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickOk
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickOkIfShown
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickRightToolbarButton
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.doesNotHaveText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.input
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isChecked
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isNotChecked
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isVisible
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.longClick
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.not
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.optional
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.scrollUntil
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.string
import com.kylecorry.trail_sense.test_utils.ManualLaunch
import com.kylecorry.trail_sense.test_utils.TestUtils.waitFor
import com.kylecorry.trail_sense.test_utils.TestData
import com.kylecorry.trail_sense.test_utils.TestUtils.back
import com.kylecorry.trail_sense.test_utils.TestUtils.context
import com.kylecorry.trail_sense.test_utils.ToolTestBase
import com.kylecorry.trail_sense.test_utils.notifications.notification
import com.kylecorry.trail_sense.tools.navigation.infrastructure.alerts.NavigationAlerter
import com.kylecorry.trail_sense.tools.navigation.infrastructure.background.BackgroundNavigationAlerter
import com.kylecorry.trail_sense.tools.paths.infrastructure.BacktrackAutomations
import com.kylecorry.trail_sense.tools.paths.infrastructure.alerts.BacktrackAlerter
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Test
import java.time.Instant

class ToolNavigationTest : ToolTestBase(Tools.NAVIGATION, Coordinate(42.03, -71.97)) {
    @Test
    fun showsTheBearingElevationAndSensorStatus() {
        // Compass bearing, elevation and sensor accuracy come from the emulator's sensors
        hasText(Regex("\\s*\\d+°\\s+[NSEW]+"))
        hasText(Regex("-?\\d+ ft"))
        // Not pinned on staging builds, where showsTheCurrentLocation can't run
        hasText(Regex("-?\\d+\\.\\d+°,\\s+-?\\d+\\.\\d+°"))
        hasText(Regex("\\d+\\.\\d+ mph"))

        click(Regex("(Poor|Moderate|Good|Stale|Unavailable)"))
        hasText(string(R.string.accuracy_info_title))
        clickOk()
    }

    @Test
    fun canAdjustLayersAndSetADestinationBearing() {
        canAdjustLayers()

        any(
            { click(R.id.radar_compass, waitForTime = 0) },
            { click(R.id.linear_compass, waitForTime = 0) }
        )

        hasText(R.id.navigation_sheet_title, Regex("\\d+° [NSEW]+"))
        isVisible(R.id.navigation_arrow)
        hasText(R.id.navigation_target_bearing, Regex("\\d+° [NSEW]+"))
        hasText(R.id.navigation_tertiary_stat, string(R.string.navigation_facing), childId = R.id.stat_label)
        hasText(R.id.navigation_tertiary_stat, Regex("\\d+° [NSEW]+"), childId = R.id.stat_value)

        cancelNavigation()
        not { isVisible(R.id.navigation_sheet) }
    }

    private fun canAdjustLayers() {
        optional(OPTIONAL_WAIT_FOR_TIMEOUT) {
            longClick(R.id.radar_compass)
            scrollUntil { hasText("Location") }
            scrollUntil { hasText("Beacons") }
            scrollUntil { hasText("Paths") }
            scrollUntil { hasText("Tides") }
            scrollUntil { hasText("Photo maps") }
            scrollUntil { hasText("Trail maps") }
            clickRightToolbarButton(R.id.title)
        }
    }

    @Test
    @ManualLaunch
    fun canNavigateToABeaconCreatedInTheApp() {
        openBeaconsWithNavigationButton()

        click(R.id.create_btn)
        click("Beacon", exact = true)
        input("Name", "Test Beacon")
        input("Location", "1.0, -1.0")
        input("Elevation", "100")
        scrollUntil { input(R.id.comment, "Test Comment") }
        clickRightToolbarButton(R.id.create_beacon_title)

        isVisible(R.id.beacon_recycler)
        click("Test Beacon")
        hasText(R.id.beacon_title, "Test Beacon")
        click(string(R.string.navigate))

        hasText("Test Beacon")
        hasText("1.000000°,  -1.000000°")
        hasText("100 ft")
        isVisible(R.id.navigation_arrow)
        if (!isStagingBuild) {
            // WGS84 geodesic distance from (42.03, -71.97) to (1, -1) is 5202.22 mi (Vincenty's
            // formulae), shown without decimals. The initial great-circle bearing is 102.25 degrees true.
            hasText(R.id.navigation_primary_stat, "5202 mi", childId = R.id.stat_value)
            hasText(R.id.navigation_target_bearing, "102° E")
            // The current elevation is 0 ft, so the whole 100 ft remains
            hasText(R.id.navigation_tertiary_stat, "100 ft", childId = R.id.stat_value)
        } else {
            hasText(R.id.navigation_primary_stat, Regex("\\d+(\\.\\d+)? (ft|mi)"), childId = R.id.stat_value)
            hasText(R.id.navigation_tertiary_stat, Regex("\\d+ ft"), childId = R.id.stat_value)
        }
        // The arrival time depends on the current speed and time
        hasText(R.id.navigation_secondary_stat, Regex("(\\d+h)?\\s?(\\d+min)?\\s?(\\d+s)?"), childId = R.id.stat_value)
        hasText(R.id.navigation_secondary_stat, Regex("Arrive \\d+:\\d+\\s(AM|PM)"), childId = R.id.stat_label)

        // The notes are shown on the beacon
        click(R.id.navigation_sheet_title)
        hasText(R.id.beacon_title, "Test Beacon")
        hasText("Test Comment")
        back()

        cancelNavigation()
        doesNotHaveText("Test Beacon")
    }

    @Test
    @ManualLaunch
    fun canNavigateToANearbyBeacon() {
        openWithSavedBeacons()

        click(R.id.beaconBtn)
        // Summit is beyond the nearby distance
        doesNotHaveText("Summit")
        click("Camp")

        hasText(R.id.navigation_sheet_title, "Camp")
    }

    @Test
    fun canNavigateToABearingEnteredManually() {
        click(R.id.beaconBtn)
        click(R.id.navigation_picker_bearing)
        click(R.id.manual_bearing)
        input(R.id.bearing, "90")
        clickOk()
        clickOk()

        hasText(R.id.navigation_sheet_title, Regex("90° E"))
        cancelNavigation()
    }

    @Test
    @ManualLaunch
    fun canFollowAPathFromThePicker() {
        assumeFalse(isStagingBuild)
        relaunchTool {
            TestData.addPath(
                "Loop Trail",
                listOf(
                    PathPoint(0, 0, Coordinate(42.04, -71.97)),
                    PathPoint(0, 0, Coordinate(42.031, -71.97))
                )
            )
        }

        click(R.id.beaconBtn)
        openFromPicker(R.id.navigation_picker_paths)
        click("Loop Trail")
        click(R.id.path_direction_to_end)

        hasText(R.id.navigation_sheet_title, "Loop Trail")
    }

    @Test
    @ManualLaunch
    fun asksForTheDirectionOfANearbyPathWhenNeitherIsMoreLikely() {
        assumeFalse(isStagingBuild)
        relaunchTool {
            TestData.addPath(
                "Ridge Trail",
                listOf(
                    PathPoint(0, 0, Coordinate(42.03, -71.98)),
                    PathPoint(0, 0, Coordinate(42.03, -71.96))
                )
            )
        }

        click(R.id.beaconBtn)
        click("Ridge Trail")
        hasText(R.id.path_direction_to_start, string(R.string.path_direction_to_start))
        click(R.id.path_direction_to_start)

        hasText(R.id.navigation_sheet_title, "Ridge Trail")
    }

    @Test
    @ManualLaunch
    fun canRetraceStepsFromThePicker() {
        assumeFalse(isStagingBuild)
        relaunchTool {
            TestData.addPath(
                "Morning Walk",
                listOf(
                    PathPoint(0, 0, Coordinate(42.04, -71.97), time = Instant.now().minusSeconds(3600)),
                    PathPoint(0, 0, Coordinate(42.03, -71.97), time = Instant.now().minusSeconds(60))
                ),
                owner = PathOwner.Backtrack
            )
        }

        click(R.id.beaconBtn)
        click(string(R.string.retrace_your_steps))

        hasText(R.id.navigation_sheet_title, "Morning Walk")
    }

    @Test
    fun canOpenTheBeaconsAndPathsToolsFromThePicker() {
        longPressInPicker(R.id.navigation_picker_beacons)
        hasText(R.id.beacon_title, string(R.string.beacons))

        back()
        longPressInPicker(R.id.navigation_picker_paths)
        hasText(R.id.paths_title, string(R.string.paths))
    }

    @Test
    fun canStartAndStopBacktrackFromThePicker() {
        click(R.id.beaconBtn)
        hasText(R.id.navigation_picker_backtrack_status, string(R.string.off))

        click(R.id.navigation_picker_backtrack_toggle)
        clickOkIfShown()
        hasText(R.id.navigation_picker_backtrack_status, Regex("${string(R.string.recording)}.*"))

        click(R.id.navigation_picker_backtrack_toggle)
        hasText(R.id.navigation_picker_backtrack_status, string(R.string.off))
    }

    @Test
    fun hasWorkingTrueNorthIndicator() {
        click(R.id.north_reference_indicator)
        hasText(string(R.string.true_north))
        hasText(string(R.string.true_north_description))
        click(string(R.string.settings))
        hasText(string(R.string.pref_compass_sensor_title))
        back()
    }

    @Test
    fun hasWorkingQuickActions() {
        clickLeftToolbarButton(R.id.navigation_title)
        isVisible(R.id.paths_title)
        back()

        clickRightToolbarButton(R.id.navigation_title)
        clickOkIfShown()
        isVisible(R.id.map_list_title)
        back()
    }

    @Test
    fun canCreateABeaconFromTheBeaconButton() {
        longClick(R.id.beaconBtn)
        hasText(string(R.string.create_beacon))
        // Defaults to the current location
        hasText("42.030000°,  -71.970000°")
        back()
        click(string(R.string.dialog_leave))
        back()
    }

    // The current location is fixed at (42.03, -71.97) and the beacons are at known offsets from it
    // (verified with an independent calculation):
    // - Camp: 0.69 mi due north
    // - Summit: 40.40 mi at 36 degrees true (about 50 degrees magnetic, the declination is -14)

    private fun openWithSavedBeacons() {
        assumeFalse(isStagingBuild)
        relaunchTool { seedBeacons() }
    }

    private fun seedBeacons() {
        TestData.addBeacon(
            "Summit",
            Coordinate(42.5, -71.5),
            elevation = 304.8f,
            comment = "Great view"
        )
        TestData.addBeacon("Camp", Coordinate(42.04, -71.97), elevation = 100f)
    }

    @Test
    @ManualLaunch
    fun showsTheCurrentLocation() {
        openWithSavedBeacons()

        hasText("42.030000°,  -71.970000°")
        hasText("0.0 mph")
        hasText(string(R.string.true_north))
    }

    @Test
    @ManualLaunch
    fun canNavigateToABeaconFromTheList() {
        openWithSavedBeacons()

        navigateToBeacon("Summit")

        hasText(R.id.navigation_sheet_title, "Summit")
        hasText("42.500000°,  -71.500000°")
        // Non-breaking spaces keep the elevation together if the subtitle wraps
        hasText("(Ele. 1000 ft)")
        hasText(R.id.navigation_primary_stat, "40.41 mi", childId = R.id.stat_value)
        hasText(R.id.navigation_tertiary_stat, "1000 ft", childId = R.id.stat_value)
        hasText(R.id.navigation_tertiary_stat, string(R.string.navigation_remaining_gain), childId = R.id.stat_label)
        hasText(R.id.navigation_secondary_stat, Regex("(\\d+h)?\\s?(\\d+min)?\\s?(\\d+s)?"), childId = R.id.stat_value)
    }

    @Test
    @ManualLaunch
    fun canSwitchTheDestination() {
        openWithSavedBeacons()

        navigateToBeacon("Summit")
        hasText(R.id.navigation_primary_stat, "40.41 mi", childId = R.id.stat_value)

        cancelNavigation()
        waitForUndoToClose()
        doesNotHaveText("Summit")

        navigateToBeacon("Camp")
        hasText(R.id.navigation_sheet_title, "Camp")
        hasText(R.id.navigation_primary_stat, "0.69 mi", childId = R.id.stat_value)
        doesNotHaveText("Summit")
    }

    @Test
    @ManualLaunch
    fun canTurnOnBackgroundNavigationAndBacktrackOnTheFirstNavigation() {
        openWithNavigationOptions()

        navigateToBeacon("Camp")
        hasText(string(R.string.navigation_options))
        isNotChecked(R.id.background_navigation_switch)
        isNotChecked(R.id.backtrack_switch)
        click(R.id.background_navigation_switch)
        click(R.id.backtrack_switch)
        click(string(R.string.done))

        hasBackgroundGuidance("Camp", Regex("0° N • 0\\.69 mi • .+ \\(\\d+:\\d+ [AP]M\\)"))
        waitFor(10000) { notification(BacktrackAlerter.NOTIFICATION_ID) }
        assertEquals(2, enabledBacktrackAutomations())
        assertTrue(UserPreferences(context).paths.stopOnlyAutomaticBacktrack)

        cancelNavigation()
        not(waitForTime = 10000) { notification(BackgroundNavigationAlerter.NOTIFICATION_ID) }
        not(waitForTime = 10000) { notification(BacktrackAlerter.NOTIFICATION_ID) }
        waitForUndoToClose()

        navigateToBeacon("Camp")
        hasBackgroundGuidance("Camp", Regex("0° N • 0\\.69 mi • .+"))
        doesNotHaveText(string(R.string.navigation_options))
        cancelNavigation()
    }

    @Test
    @ManualLaunch
    fun dismissingTheNavigationOptionsKeepsTheSettings() {
        openWithNavigationOptions()

        navigateToBeacon("Camp")
        hasText(string(R.string.navigation_options))
        click(R.id.background_navigation_switch)
        click(R.id.backtrack_switch)
        back(requireSuccess = false)

        not { hasText(string(R.string.navigation_options), waitForTime = 0) }
        hasText(R.id.navigation_sheet_title, "Camp")
        assertFalse(UserPreferences(context).navigation.isBackgroundNavigationEnabled)
        assertEquals(0, enabledBacktrackAutomations())
        cancelNavigation()
        waitForUndoToClose()

        navigateToBeacon("Camp")
        hasText(R.id.navigation_sheet_title, "Camp")
        doesNotHaveText(string(R.string.navigation_options))
    }

    @Test
    @ManualLaunch
    fun navigationOptionsHideBacktrackWhenItIsAlreadyAutomated() {
        openWithNavigationOptions {
            UserPreferences(context).navigation.isBackgroundNavigationEnabled = true
            runBlocking { getAppService<AutomationRepo>().setEnabled(BacktrackAutomations.start, true) }
        }

        navigateToBeacon("Camp")
        isChecked(R.id.background_navigation_switch)
        not { isVisible(R.id.backtrack_switch, waitForTime = 0) }
        click(R.id.background_navigation_switch)
        click(string(R.string.done))

        not(waitForTime = 10000) { notification(BackgroundNavigationAlerter.NOTIFICATION_ID) }
        assertEquals(1, enabledBacktrackAutomations())
        cancelNavigation()
    }

    @Test
    @ManualLaunch
    fun backgroundNavigationOnlyShowsTheDirectionOfABearing() {
        assumeFalse(isStagingBuild)
        relaunchTool { UserPreferences(context).navigation.isBackgroundNavigationEnabled = true }

        click(R.id.beaconBtn)
        click(R.id.navigation_picker_bearing)
        click(R.id.manual_bearing)
        input(R.id.bearing, "90")
        clickOk()
        clickOk()

        waitFor(10000) {
            val extras = notification(BackgroundNavigationAlerter.NOTIFICATION_ID).notification.notification.extras
            assertEquals(string(R.string.bearing), extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            assertEquals("90° E", extras.getCharSequence(Notification.EXTRA_TEXT).toString())
            assertEquals(null, extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
        }
        cancelNavigation()
    }

    @Test
    @ManualLaunch
    fun backgroundNavigationFollowsAPathAsTheManualLocationChanges() {
        assumeFalse(isStagingBuild)
        relaunchTool {
            UserPreferences(context).navigation.isBackgroundNavigationEnabled = true
            TestData.addPath(
                "Loop Trail",
                listOf(
                    PathPoint(0, 0, Coordinate(42.03, -71.97)),
                    PathPoint(0, 0, Coordinate(42.05, -71.97))
                )
            )
        }

        click(R.id.beaconBtn)
        openFromPicker(R.id.navigation_picker_paths)
        click("Loop Trail")
        click(R.id.path_direction_to_end)
        hasBackgroundGuidance("Loop Trail", Regex("0° N • 1\\.38 mi • .+"))
        assertEquals(0, backgroundProgress())

        UserPreferences(context).gps.locationOverride = Coordinate(42.04, -71.97)
        hasBackgroundGuidance("Loop Trail", Regex("0° N • 0\\.69 mi • .+"))
        assertEquals(50, backgroundProgress())
        cancelNavigation()
    }

    @Test
    @ManualLaunch
    fun alertsWhenOffTrackAndOnArrival() {
        assumeFalse(isStagingBuild)
        relaunchTool {
            UserPreferences(context).navigation.offTrackAlertMode = AlertMode.Alarm
            TestData.addPath(
                "Loop Trail",
                listOf(
                    PathPoint(0, 0, Coordinate(42.03, -71.97)),
                    PathPoint(0, 0, Coordinate(42.05, -71.97))
                )
            )
        }

        click(R.id.beaconBtn)
        openFromPicker(R.id.navigation_picker_paths)
        click("Loop Trail")
        click(R.id.path_direction_to_end)
        hasText(R.id.navigation_sheet_title, "Loop Trail")
        moveTo(Coordinate(42.04, -71.97))
        hasText(R.id.navigation_primary_stat, "0.69 mi", childId = R.id.stat_value)

        // 0.002 degrees of longitude is 165 m (543 ft) at this latitude
        moveTo(Coordinate(42.04, -71.968))
        hasText(R.id.navigation_subtitle, Regex("Off track • 54\\d ft away"))
        hasAlert(
            NavigationAlerter.OFF_TRACK_NOTIFICATION_ID,
            NavigationToolRegistration.NOTIFICATION_CHANNEL_OFF_TRACK_ALARM,
            "Off track",
            Regex("Loop Trail • 54\\d ft away")
        )

        moveTo(Coordinate(42.041, -71.97))
        not(waitForTime = 10000) { notification(NavigationAlerter.OFF_TRACK_NOTIFICATION_ID) }
        not { isVisible(R.id.navigation_subtitle, waitForTime = 0) }

        moveTo(Coordinate(42.0499, -71.97))
        hasAlert(
            NavigationAlerter.ARRIVED_NOTIFICATION_ID,
            NavigationToolRegistration.NOTIFICATION_CHANNEL_ARRIVED_ALERT,
            "Arrived",
            Regex("Loop Trail")
        )
        hasText(R.id.navigation_sheet_title, "Loop Trail")

        cancelNavigation()
        not(waitForTime = 10000) { notification(NavigationAlerter.ARRIVED_NOTIFICATION_ID) }
    }

    private fun moveTo(location: Coordinate) {
        UserPreferences(context).gps.locationOverride = location
    }

    private fun hasAlert(id: Int, channel: String, title: String, text: Regex) {
        waitFor(10000) {
            val alert = notification(id).notification.notification
            assertEquals(channel, alert.channelId)
            assertEquals(title, alert.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            val actual = alert.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
            assertTrue(actual, text.matches(actual))
        }
    }

    private fun backgroundProgress(): Int {
        return notification(BackgroundNavigationAlerter.NOTIFICATION_ID).notification.notification.extras
            .getInt(Notification.EXTRA_PROGRESS)
    }

    private fun openWithNavigationOptions(beforeLaunch: () -> Unit = {}) {
        assumeFalse(isStagingBuild)
        relaunchTool {
            seedBeacons()
            UserPreferences(context).navigation.showNavigationOptions = true
            beforeLaunch()
        }
    }

    private fun hasBackgroundGuidance(title: String, text: Regex) {
        waitFor(10000) {
            val extras = notification(BackgroundNavigationAlerter.NOTIFICATION_ID).notification.notification.extras
            assertEquals(title, extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            val actual = extras.getCharSequence(Notification.EXTRA_TEXT).toString()
            assertTrue(actual, text.matches(actual))
            assertEquals(
                string(R.string.manual_location),
                extras.getCharSequence(Notification.EXTRA_SUB_TEXT).toString()
            )
        }
    }

    private fun enabledBacktrackAutomations(): Int = runBlocking {
        val rules = getAppService<AutomationRepo>().getAll().first()
        listOf(BacktrackAutomations.start, BacktrackAutomations.stop).count { it in rules }
    }

    private fun cancelNavigation() {
        click(R.id.navigation_cancel)
        hasText(string(R.string.navigation_cancelled))
    }

    // The undo snackbar covers the beacon button until it times out
    private fun waitForUndoToClose() {
        not(waitForTime = 15000) { hasText(string(R.string.navigation_cancelled)) }
    }

    private fun longPressInPicker(buttonId: Int) {
        click(R.id.beaconBtn)
        click(buttonId, holdDuration = 1000)
    }

    private fun openBeaconsWithNavigationButton() {
        relaunchTool {
            PreferencesSubsystem.getInstance(context).preferences.putBoolean(
                context.getString(R.string.pref_navigation_show_menu),
                false
            )
        }
        click(R.id.beaconBtn)
    }

    private fun openFromPicker(buttonId: Int) {
        click(buttonId)
        // WHY: The closing sheet's Nearby list can have the same names as the dialog which replaces it
        not { isVisible(R.id.navigation_picker_list) }
    }

    private fun navigateToBeacon(name: String) {
        click(R.id.beaconBtn)
        openFromPicker(R.id.navigation_picker_beacons)
        click(name)
    }
}

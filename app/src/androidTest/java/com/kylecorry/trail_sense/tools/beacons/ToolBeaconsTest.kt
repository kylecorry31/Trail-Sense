package com.kylecorry.trail_sense.tools.beacons

import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.test_utils.AutomationLibrary
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.click
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickOk
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickRightToolbarButton
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.deleteListItem
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.doesNotHaveText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasDataPoint
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasTextsInOrder
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.input
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isChecked
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isNotChecked
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isVisible
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.scrollToEnd
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.string
import com.kylecorry.trail_sense.test_utils.ManualLaunch
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.scrollUntil
import com.kylecorry.trail_sense.test_utils.TestData
import com.kylecorry.trail_sense.test_utils.TestUtils.back
import com.kylecorry.trail_sense.test_utils.TestUtils.backIfPossible
import com.kylecorry.trail_sense.test_utils.TestUtils.clickListItemMenu
import com.kylecorry.trail_sense.test_utils.TestUtils.waitFor
import com.kylecorry.trail_sense.test_utils.ToolTestBase
import com.kylecorry.trail_sense.test_utils.views.ListItem
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import org.junit.Assume.assumeFalse
import org.junit.Test

class ToolBeaconsTest : ToolTestBase(Tools.BEACONS, Coordinate(42.03, -71.97)) {

    @Test
    fun canCreateABeaconWithoutAName() {
        click(R.id.create_btn)
        click(string(R.string.beacon), exact = true)
        input(R.id.beacon_location, "42, -72")
        clickRightToolbarButton(R.id.create_beacon_title)

        hasText("42.000000°,  -72.000000°")
        click("42.000000°,  -72.000000°")
        hasText(R.id.beacon_title, "42.000000°,  -72.000000°")
    }

    @Test
    fun canCreateABeaconAndViewItsDetails() {
        hasText(R.id.beacon_title, string(R.string.beacons))

        // No beacons by default
        hasText(R.id.beacon_empty_text, string(R.string.no_beacons))

        click(R.id.create_btn)
        click(string(R.string.beacon), exact = true)

        hasText(R.id.create_beacon_title, string(R.string.create_beacon))

        input(R.id.beacon_name, "Test beacon")
        input(R.id.beacon_location, "42, -72")
        input(R.id.beacon_elevation, "1000")

        isNotChecked(R.id.create_at_distance)

        scrollUntil(R.id.create_beacon_scroll) {
            hasText(R.id.beacon_group_picker, string(R.string.no_group))
        }
        hasText(R.id.beacon_color_picker, string(R.string.color))
        hasText(R.id.beacon_icon_picker, string(R.string.icon))

        scrollUntil(R.id.create_beacon_scroll) { input(R.id.comment, "Test notes") }

        clickRightToolbarButton(R.id.create_beacon_title)

        hasText(R.id.beacon_title, string(R.string.beacons))
        hasText("Test beacon")

        click("Test beacon")
        hasText(R.id.beacon_title, "Test beacon")
        hasText(R.id.beacon_title, "42.000000°,  -72.000000°")

        hasText(R.id.beacon_altitude, "1000 ft")
        hasText(R.id.beacon_altitude, string(R.string.elevation))
        if (!isStagingBuild) {
            // WGS84 geodesic distance from (42.03, -71.97) to (42, -72) is 2.5829 mi (Vincenty's formulae)
            hasText(R.id.beacon_distance, "2.58 mi", waitForTime = AutomationLibrary.GPS_WAIT_FOR_TIMEOUT)
        } else {
            hasText(
                R.id.beacon_distance,
                Regex("\\d+\\.?\\d* (mi|ft)"),
                waitForTime = AutomationLibrary.GPS_WAIT_FOR_TIMEOUT
            )
        }
        hasText(R.id.beacon_distance, string(R.string.distance))
        // The environment values below depend on the current date
        hasText(R.id.beacon_temperature, Regex("\\d+ °F / \\d+ °F"))
        hasText(R.id.beacon_temperature, string(R.string.temperature_high_low))
        hasText(R.id.beacon_sunrise, Regex("\\d+:\\d+ (AM|PM)"))
        hasText(R.id.beacon_sunrise, string(R.string.sunrise))
        hasText(R.id.beacon_sunset, Regex("\\d+:\\d+ (AM|PM)"))
        hasText(R.id.beacon_sunset, string(R.string.sunset))
        hasText(R.id.beacon_tide, Regex("(High|Low|Half)"))
        hasText(R.id.beacon_tide, string(R.string.tide))
        hasText(R.id.comment_text, "Test notes")
    }

    @Test
    @ManualLaunch
    fun canShareAndEditABeacon() {
        openWithATestBeacon()

        click("Test beacon")
        hasText(R.id.beacon_title, "Test beacon")

        clickRightToolbarButton(R.id.beacon_title)
        click(string(R.string.share_ellipsis))

        hasText(string(android.R.string.copy))
        hasText(string(R.string.qr_code))
        hasText(string(R.string.maps))
        hasText(string(R.string.share_action_send))

        backIfPossible()

        click(R.id.edit_btn)
        hasText(R.id.create_beacon_title, string(R.string.create_beacon))
        hasText(R.id.beacon_name, "Test beacon")
        hasText(R.id.beacon_location, "42.000000°,  -72.000000°")
        hasText(R.id.beacon_elevation, "1000")
        isNotChecked(R.id.create_at_distance)

        scrollUntil(R.id.create_beacon_scroll) {
            hasText(R.id.beacon_group_picker, string(R.string.no_group))
        }
        scrollUntil(R.id.create_beacon_scroll) {
            hasText(R.id.beacon_color_picker, string(R.string.color))
        }
        scrollUntil(R.id.create_beacon_scroll) {
            hasText(R.id.beacon_icon_picker, string(R.string.icon))
        }

        scrollUntil(R.id.create_beacon_scroll) { hasText(R.id.comment, "Test notes") }
        input(R.id.comment, "Test notes 2")

        clickRightToolbarButton(R.id.create_beacon_title)

        hasText(R.id.beacon_title, "Test beacon")
        hasText(R.id.comment_text, "Test notes 2")
    }

    @Test
    fun canCreateAGroupAndAddABeaconToIt() {
        click(R.id.create_btn)
        click(string(R.string.group))

        input(string(R.string.name), "Test group")
        clickOk()

        hasText("Test group")
        hasText("0 beacons")
        click("Test group")
        hasText("No beacons")

        click(R.id.create_btn)
        click(string(R.string.beacon))

        input(R.id.beacon_name, "Test beacon 2")
        input(R.id.beacon_location, "42, -72")

        scrollUntil(R.id.create_beacon_scroll) { hasText("Test group") }

        clickRightToolbarButton(R.id.create_beacon_title)

        hasText(R.id.beacon_title, "Test group")
        hasText("Test beacon 2")
        backIfPossible()
        hasText("Test group")
        hasText("1 beacon")
    }

    @Test
    @ManualLaunch
    fun canMoveABeaconIntoAGroup() {
        assumeFalse(isStagingBuild)
        relaunchTool {
            // Nearer than the group's beacon, so it is the first item in the list
            TestData.addBeacon("Test beacon", Coordinate(42.04, -71.97))
            val group = TestData.addBeaconGroup("Test group")
            TestData.addBeacon("Test beacon 2", Coordinate(42.0, -72.0), groupId = group)
        }

        hasText("1 beacon")
        clickListItemMenu("Move to")
        click("Test group")
        click("Move")
        hasText("2 beacons")
        doesNotHaveText("Test beacon", exact = true)

        click("Test group")
        hasText("Test beacon")
        hasText("Test beacon 2")
        backIfPossible()
    }

    @Test
    @ManualLaunch
    fun canDeleteABeaconInAGroup() {
        assumeFalse(isStagingBuild)
        relaunchTool {
            val group = TestData.addBeaconGroup("Test group")
            TestData.addBeacon("Test beacon", Coordinate(42.04, -71.97), groupId = group)
            TestData.addBeacon("Test beacon 2", Coordinate(42.0, -72.0), groupId = group)
        }

        click("Test group")
        // The beacons are sorted by distance, so the first one is the nearest
        deleteListItem()
        hasText("Test beacon 2")
        doesNotHaveText("Test beacon", exact = true)
        backIfPossible()
    }

    @Test
    @ManualLaunch
    fun canToggleRenameAndDeleteAGroup() {
        assumeFalse(isStagingBuild)
        relaunchTool {
            val group = TestData.addBeaconGroup("Test group")
            TestData.addBeacon("Test beacon 2", Coordinate(42.0, -72.0), groupId = group)
        }

        click("Test group")
        clickListItemMenu("Test beacon 2", string(R.string.hide))
        clickListItemMenu("Test beacon 2", string(R.string.show))
        backIfPossible()

        clickListItemMenu("Rename")
        input("Test group", "Test group 2")
        clickOk()
        hasText("Test group 2")
        doesNotHaveText("Test group", exact = true)

        deleteListItem()
        hasText("No beacons")
        doesNotHaveText("Test group 2", exact = true)
    }

    @Test
    @ManualLaunch
    fun canManageBeaconImages() {
        openWithATestBeacon()

        click("Test beacon")
        click(R.id.edit_btn)

        takePhoto()
        scrollUntil(R.id.create_beacon_scroll) { hasText(R.id.photo_position, "Image 1/1") }

        click(R.id.next_photo_button)
        takePhoto()
        scrollUntil(R.id.create_beacon_scroll) { hasText(R.id.photo_position, "Image 2/2") }

        click(R.id.photo_upload_menu_button)
        click("Set as default")
        hasText(R.id.photo_position, "Image 1/2")

        clickRightToolbarButton(R.id.create_beacon_title)

        scrollUntil(R.id.beacon_scroll) { hasText(R.id.photo_position, "Image 1/2") }
        click(R.id.next_photo_button)
        hasText(R.id.photo_position, "Image 2/2")
        scrollUntil(R.id.beacon_scroll) { hasText(R.id.comment_text, "Test notes") }

        click(R.id.edit_btn)
        scrollUntil(R.id.create_beacon_scroll) { hasText(R.id.photo_position, "Image 1/2") }
        click(R.id.photo_upload_menu_button)
        click("Delete")
        clickOk()
        hasText(R.id.photo_position, "Image 1/1")
        clickRightToolbarButton(R.id.create_beacon_title)

        hasText(R.id.beacon_title, "Test beacon")
        doesNotHaveText("Image 1/2")
    }

    private fun takePhoto() {
        scrollUntil(R.id.create_beacon_scroll) { click("Take photo") }
        waitFor {
            // WHY: The click can land before the list settles, so repeat it until the camera is open
            try {
                isVisible(R.id.capture_button, waitForTime = 1)
            } catch (e: Throwable) {
                click("Take photo", waitForTime = 1)
                throw e
            }
        }
        click(R.id.capture_button)
    }

    private fun openWithATestBeacon() {
        assumeFalse(isStagingBuild)
        relaunchTool {
            TestData.addBeacon(
                "Test beacon",
                Coordinate(42.0, -72.0),
                elevation = 304.8f,
                comment = "Test notes"
            )
        }
    }

    // Beacons are placed at known offsets from the current location (42.03, -71.97) so the distances
    // and directions can be checked. They were verified by an independent calculation:
    // - Camp: 0.69 mi due north
    // - Parking: 4.15 mi at 120 degrees
    // - Lake: 14.84 mi at 233 degrees
    // - Summit: 40.40 mi at 36 degrees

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
        TestData.addBeacon("Lake", Coordinate(41.9, -72.2))
        val group = TestData.addBeaconGroup("Trailheads")
        TestData.addBeacon("Parking", Coordinate(42.0, -71.9), groupId = group)
    }

    @Test
    @ManualLaunch
    fun listIsSortedByDistanceFromTheCurrentLocation() {
        openWithSavedBeacons()

        hasTextsInOrder(
            ListItem.title,
            listOf("Camp", "Trailheads", "Lake", "Summit")
        )
        hasTextsInOrder(
            ListItem.description,
            listOf("0.69 mi", "1 beacon", "14.86 mi", "40.41 mi")
        )
    }

    @Test
    @ManualLaunch
    fun groupsIncludeNestedBeaconsInCountsAndDistanceOrder() {
        assumeFalse(isStagingBuild)
        relaunchTool {
            val group = TestData.addBeaconGroup("Trailheads")
            val nested = TestData.addBeaconGroup("Parking", group)
            TestData.addBeacon("Near", Coordinate(42.04, -71.97), groupId = nested)
            TestData.addBeacon("Far", Coordinate(42.5, -71.5), groupId = group)
            TestData.addBeacon("Camp", Coordinate(42.1, -71.97))
            TestData.addBeaconGroup("Empty")
        }

        hasTextsInOrder(ListItem.title, listOf("Trailheads", "Camp", "Empty"))
        hasText("2 beacons")
        click("Trailheads")
        hasTextsInOrder(ListItem.title, listOf("Parking", "Far"))
        hasText("1 beacon")
    }

    @Test
    @ManualLaunch
    fun groupsListTheirBeacons() {
        openWithSavedBeacons()

        click("Trailheads")

        hasText(R.id.beacon_title, "Trailheads")
        hasText("Parking")
        // 4.15 mi on a spherical earth
        hasText(Regex("4\\.1[56] mi"))
        doesNotHaveText("Camp")
    }

    @Test
    @ManualLaunch
    fun canSearchByName() {
        openWithSavedBeacons()

        input(R.id.searchbox, "lak")
        hasText("Lake")
        doesNotHaveText("Summit")
        doesNotHaveText("Camp")

        // Beacons inside of groups are found too
        input(R.id.searchbox, "park")
        hasText("Parking")
        doesNotHaveText("Lake")

        input(R.id.searchbox, "")
        hasText("Summit")
        hasText("Trailheads")
    }

    @Test
    @ManualLaunch
    fun detailsShowTheSavedBeacon() {
        openWithSavedBeacons()

        click("Summit")

        hasText(R.id.beacon_title, "Summit")
        hasText(R.id.beacon_title, "42.500000°,  -71.500000°")
        // Stored in meters, displayed in feet
        hasDataPoint("1000 ft", string(R.string.elevation))
        hasDataPoint("40.41 mi", string(R.string.distance))
        hasText(R.id.comment_text, "Great view")
    }

    @Test
    @ManualLaunch
    fun canNavigateToABeacon() {
        openWithSavedBeacons()

        click("Summit")
        click(string(R.string.navigate))

        hasText(R.id.navigation_sheet_title, "Summit")
        hasText(R.id.navigation_primary_stat, "40.41 mi", childId = R.id.stat_value)
    }

    @Test
    @ManualLaunch
    fun canCreateABeaconAtADistanceAndBearing() {
        openWithSavedBeacons()

        click(R.id.create_btn)
        click(string(R.string.beacon), exact = true)
        input(R.id.beacon_name, "Mile north")
        input(R.id.beacon_location, "42, -72")
        click(R.id.create_at_distance)
        isChecked(R.id.create_at_distance)

        input(string(R.string.distance), "5280")
        click(string(R.string.enter_manually))
        input(R.id.bearing, "0")
        click(R.id.true_north)
        clickOk()

        scrollToEnd(R.id.create_beacon_scroll)
        clickRightToolbarButton(R.id.create_beacon_title)

        // One mile north of 42, -72
        click("Mile north")
        hasText(R.id.beacon_title, Regex("42\\.0144\\d\\d°,\\s+-72\\.0000\\d\\d°"))
        back()
    }

}

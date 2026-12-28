package com.kylecorry.trail_sense.tools.triangulate

import androidx.test.uiautomator.Direction
import com.kylecorry.andromeda.camera.Camera
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.backUntil
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.click
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickOk
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.input
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isNotVisible
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isVisible
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.scrollUntil
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.string
import com.kylecorry.trail_sense.test_utils.ManualLaunch
import com.kylecorry.trail_sense.test_utils.TestUtils.back
import com.kylecorry.trail_sense.test_utils.TestUtils.backIfPossible
import com.kylecorry.trail_sense.test_utils.TestUtils.context
import com.kylecorry.trail_sense.test_utils.TestUtils.recreateCurrentActivity
import com.kylecorry.trail_sense.test_utils.ToolTestBase
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import org.junit.Test

class ToolTriangulateLocationTest : ToolTestBase(Tools.TRIANGULATE_LOCATION) {

    @Test
    fun triangulatesNearbyLocations() {
        enterLocation("41.9998, -72", "0", trueNorth = true)
        switchLocation(1, 2)
        enterLocation("42, -72.0002", "90", trueNorth = true)
        scrollToTop()
        hasText(R.id.triangulate_title, "42.000000°,  -72.000000°")
    }

    // Two true bearings are used for the destination: a sight line due north along the 72 W
    // meridian from 41.99 N, and one due east from 42 N, 72.01 W. They cross at 42 N, 72 W (the
    // great circle from the second point drops by only 0.0000004 degrees over that distance).
    @Test
    fun triangulatesADestinationFromTwoBearings() {
        triangulateDestination()
    }

    @Test
    @ManualLaunch
    fun canShareTheTriangulatedLocation() {
        openWithATriangulatedDestination()

        click(string(R.string.share_ellipsis))
        hasText(string(android.R.string.copy))
        hasText(string(R.string.qr_code))
        hasText(string(R.string.maps))
        hasText(string(R.string.share_action_send))
        backIfPossible()
    }

    @Test
    @ManualLaunch
    fun canCreateABeaconFromTheTriangulatedLocation() {
        openWithATriangulatedDestination()

        click(string(R.string.beacon), exact = true)
        hasText(R.id.create_beacon_title, string(R.string.create_beacon))
        hasText(R.id.beacon_location, "42.000000°,  -72.000000°")
        back()
        click(string(R.string.dialog_leave))
        backUntil {
            hasText(R.id.triangulate_title, "42.000000°,  -72.000000°")
        }
    }

    @Test
    @ManualLaunch
    fun canNavigateToTheTriangulatedLocation() {
        openWithATriangulatedDestination()

        click(string(R.string.navigate))
        isVisible(R.id.navigation_title)
        hasText(string(R.string.location))
        backUntil {
            hasText(R.id.triangulate_title, "42.000000°,  -72.000000°")
        }
    }

    // Sight lines from the landmarks at 40.5 N, 9.5 E (295 true) and 40 N, 10 E (220 true) cross
    // at 40.2296 N, 10.2527 E on a sphere (a great circle intersection), which is within 16 m of
    // the expected location
    @Test
    fun triangulatesMyLocationFromTwoLandmarks() {
        click(string(R.string.my_location))
        enterLocation("40.5, 9.5", "295", trueNorth = true)
        switchLocation(1, 2)
        enterLocation("40, 10", "220", trueNorth = true)

        scrollToTop()
        val expected = Coordinate(40.229722, 10.252778)
        hasText(R.id.triangulate_title, message = "Expected location within 30 meters") {
            val actual = Coordinate.parse(it)
            actual != null && actual.distanceTo(expected) < 30
        }
    }

    @Test
    @ManualLaunch
    fun showsAnErrorWhenTheLocationsCannotBeTriangulated() {
        val landmark = Coordinate(40.5, 9.5)
        openWithSightings(true, landmark to 295f, landmark to 220f)

        hasText(R.id.triangulate_title, string(R.string.could_not_triangulate))
    }

    @Test
    @ManualLaunch
    fun canResetTheTriangulation() {
        openWithATriangulatedDestination()
        isVisible(R.id.actions)

        scrollUntil {
            click(string(R.string.reset), exact = true)
        }
        isNotVisible(R.id.actions)
        scrollToTop()
        verifyLocationIsReset()
        switchLocation(1, 2)
        verifyLocationIsReset()
    }

    @Test
    fun canSightABearingAfterTheActivityIsRecreated() {
        assumeFalse(isStagingBuild)
        assumeTrue(Camera.hasBackCamera(context))

        scrollUntil {
            click(R.id.camera_btn)
        }
        isVisible(R.id.capture_button)

        recreateCurrentActivity()

        click(R.id.capture_button)
        scrollUntil {
            hasText(R.id.bearing, message = "Expected a bearing") {
                it != string(R.string.direction_not_set)
            }
        }
    }

    private fun openWithATriangulatedDestination() {
        openWithSightings(
            false,
            Coordinate(41.99, -72.0) to 0f,
            Coordinate(42.0, -72.01) to 90f
        )
        hasText(R.id.triangulate_title, "42.000000°,  -72.000000°")
    }

    private fun openWithSightings(
        isMyLocation: Boolean,
        vararg sightings: Pair<Coordinate, Float>
    ) {
        assumeFalse(isStagingBuild)
        relaunchTool {
            val prefs = PreferencesSubsystem.getInstance(context).preferences
            prefs.putBoolean("state_triangulate_self", isMyLocation)
            sightings.forEachIndexed { index, (location, trueBearing) ->
                val number = index + 1
                prefs.putCoordinate("state_triangulate_location$number", location)
                prefs.putFloat("state_triangulate_bearing$number", trueBearing)
                prefs.putBoolean("state_triangulate_true_north$number", true)
            }
        }
    }

    private fun triangulateDestination() {
        enterLocation("41.99, -72", "0", trueNorth = true)
        switchLocation(1, 2)
        enterLocation("42, -72.01", "90", trueNorth = true)

        scrollToTop()
        hasText(R.id.triangulate_title, "42.000000°,  -72.000000°")
    }

    // The layout can still be growing after a result is computed, so a single scroll can fall short
    private fun scrollToTop() {
        scrollUntil(direction = Direction.UP) {
            isVisible(R.id.triangulate_title)
        }
    }

    private fun verifyLocationIsReset() {
        scrollUntil {
            hasText(R.id.bearing, string(R.string.direction_not_set))
        }
    }

    private fun enterLocation(coordinate: String, bearing: String, trueNorth: Boolean = false) {
        scrollUntil {
            input(R.id.utm, coordinate)
        }
        scrollUntil {
            click(string(R.string.enter_manually))
        }
        input(R.id.bearing, bearing)
        if (trueNorth) {
            click(string(R.string.true_north))
        }
        clickOk()
    }

    private fun switchLocation(currentLocationNumber: Int, nextLocationNumber: Int) {
        scrollToTop()
        scrollUntil {
            click(string(R.string.location_number, currentLocationNumber))
        }
        scrollToTop()
        scrollUntil {
            click(string(R.string.location_number, nextLocationNumber))
        }
    }
}

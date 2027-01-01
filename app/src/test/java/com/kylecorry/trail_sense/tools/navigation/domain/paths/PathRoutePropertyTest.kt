package com.kylecorry.trail_sense.tools.navigation.domain.paths

import com.kylecorry.lynx.anyElement
import com.kylecorry.lynx.anyFloat
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyOf
import com.kylecorry.lynx.anyOrNull
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.anyWeighted
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.test_utils.anyCoordinate
import com.kylecorry.trail_sense.test_utils.anyCoordinateNear
import com.kylecorry.trail_sense.test_utils.anyTrackStep
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import org.junit.jupiter.api.Test

/**
 * The guidance shown while following a saved path.
 * Generated: a path of 2 to 20 points (some repeated), and a series of GPS fixes, mostly near the path
 * and sometimes several kilometers from it, with any accuracy or none.
 */
class PathRoutePropertyTest {

    // One GPS reading. Accuracy is in meters.
    private data class Fix(val location: Coordinate, val accuracy: Float?)

    // A path and the GPS fixes received while following it. Length is in meters.
    private data class Hike(val path: List<PathPoint>, val fixes: List<Fix>) {
        val length = RouteGeometry(path.map { it.coordinate }).length

        /** The guidance shown after each GPS fix */
        fun guidance(): List<PathGuidance> {
            val route = PathRoute(path)
            return fixes.map { fix -> route.navigate(fix.location, fix.accuracy?.let { Distance.meters(it) }) }
        }
    }

    // Neighboring points are a few hundred meters apart at most. A quarter of fixes can be about 5 km off the path.
    private fun anyHike() = anyValue {
        var last = anyCoordinate(maxLatitude = 80.0).value
        val path = List(anyInt(2, 20).value) {
            // Some points repeat, as they do when recording while standing still
            last = anyTrackStep(last, 0.003).value
            PathPoint(it.toLong(), 1, last, anyOrNull(anyFloat(-100f, 1000f)).value)
        }
        val fixes = List(anyInt(1, 15).value) {
            val spread = anyWeighted(1 to anyOf(0.05), 3 to anyOf(0.0005)).value
            val waypoint = anyElement(path).value
            val location = anyCoordinateNear(waypoint.coordinate, spread).value
            Fix(location, anyOrNull(anyFloat(0f, 200f)).value)
        }
        Hike(path, fixes)
    }

    // Checks a rule against the guidance after every fix, since guidance depends on the earlier fixes
    private fun checkEveryGuidance(isValid: (Hike, PathGuidance) -> Boolean) {
        checkThat(anyHike()).satisfies { hike ->
            hike.guidance().all { isValid(hike, it) }
        }
    }

    @Test
    fun `the distance traveled is within the path`() {
        checkEveryGuidance { hike, guidance -> guidance.distanceAlong.meters().value in 0f..hike.length }
    }

    @Test
    fun `the remaining distance is never negative`() {
        checkEveryGuidance { _, guidance ->
            val remaining = guidance.remainingDistance.meters().value
            remaining >= 0f && remaining.isFinite()
        }
    }

    @Test
    fun `progress is between zero and one`() {
        checkEveryGuidance { _, guidance -> guidance.progress in 0f..1f }
    }

    // Loss is reported as a positive number. The 0.01 m allows for rounding.
    @Test
    fun `remaining elevation gain and loss are never negative`() {
        checkEveryGuidance { _, guidance ->
            guidance.remainingElevationGain.meters().value >= -0.01f &&
                    guidance.remainingElevationLoss.meters().value >= -0.01f
        }
    }

    @Test
    fun `the target is a real location`() {
        checkEveryGuidance { _, guidance ->
            guidance.target.latitude.isFinite() && guidance.target.longitude.isFinite()
        }
    }

    @Test
    fun `the remaining route ends where the path ends`() {
        checkEveryGuidance { hike, guidance -> guidance.remainingRoute.last() == hike.path.last() }
    }
}

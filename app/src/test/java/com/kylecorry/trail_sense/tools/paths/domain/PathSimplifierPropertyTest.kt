package com.kylecorry.trail_sense.tools.paths.domain

import com.kylecorry.lynx.anyBoolean
import com.kylecorry.lynx.anyDouble
import com.kylecorry.lynx.anyElement
import com.kylecorry.lynx.anyFloat
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyPair
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.sol.science.geography.Geography
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.test_utils.anyCoordinate
import com.kylecorry.trail_sense.test_utils.anyTrackStep
import java.time.Instant
import org.junit.jupiter.api.Test

/**
 * Simplifying a saved hike. Generates short GPS tracks with pauses, small bends and missing elevations.
 */
class PathSimplifierPropertyTest {

    // Steps of up to about 11 m per axis straddle all three tolerances. IDs identify repeated locations.
    private fun anyTrack() = anyValue {
        var location = anyCoordinate(maxLatitude = 85.0).value
        List(anyInt(2, 24).value) { index ->
            location = anyTrackStep(location, 0.0001).value
            val elevation = if (anyBoolean().value) anyFloat(0f, 1000f).value else null
            PathPoint(index.toLong(), 1, location, elevation, Instant.ofEpochSecond(index.toLong()))
        }
    }

    // Matching entire records by their original index also checks elevation and timestamp preservation.
    private fun List<PathPoint>.isSubsequenceOf(track: List<PathPoint>): Boolean {
        val inOrder = zipWithNext().all { (a, b) -> a.id < b.id }
        return inOrder && all { it == track[it.id.toInt()] }
    }

    private fun anySimplification() = anyPair(anyTrack(), anyElement(PathSimplificationQuality.entries))

    @Test
    fun `simplification keeps both endpoints and preserves the order and data of retained points`() {
        checkThat(anySimplification()).satisfies { track, quality ->
            val kept = PathSimplifier.simplify(track, quality)
            val keepsEndpoints = kept.first() == track.first() && kept.last() == track.last()
            keepsEndpoints && kept.isSubsequenceOf(track)
        }
    }

    // Use the original indices so a nearby segment on the return trip cannot hide a missed bend.
    private fun List<PathPoint>.staysWithinTolerance(quality: PathSimplificationQuality, meters: Float): Boolean {
        val simplified = PathSimplifier.simplify(this, quality)
        for ((start, end) in simplified.zipWithNext()) {
            val removed = subList(start.id.toInt() + 1, end.id.toInt())
            for (point in removed) {
                val nearest = Geography.getNearestPoint(point.coordinate, start.coordinate, end.coordinate)
                if (point.coordinate.distanceTo(nearest) !in 0f..meters) return false
            }
        }
        return true
    }

    @Test
    fun `each removed point is within the selected tolerance of its replacement segment`() {
        checkThat(anyTrack()).satisfies { track ->
            tolerances.all { (quality, meters) -> track.staysWithinTolerance(quality, meters) }
        }
    }

    // Points on a meridian lie on one straight segment, even at high latitudes.
    private fun anyStraightTrack() = anyValue {
        val start = anyCoordinate(maxLatitude = 85.0).value
        val spacing = anyDouble(0.0001, 0.001).value
        List(anyInt(3, 20).value) { index ->
            val point = Coordinate(start.latitude + index * spacing, start.longitude)
            PathPoint(index.toLong(), 1, point)
        }
    }

    @Test
    fun `a straight track simplifies to its two endpoints`() {
        checkThat(anyStraightTrack()).satisfies { track ->
            val endpoints = listOf(track.first(), track.last())
            PathSimplificationQuality.entries.all { PathSimplifier.simplify(track, it) == endpoints }
        }
    }

    private val tolerances = mapOf(
        PathSimplificationQuality.Low to 8f,
        PathSimplificationQuality.Medium to 4f,
        PathSimplificationQuality.High to 2f
    )
}

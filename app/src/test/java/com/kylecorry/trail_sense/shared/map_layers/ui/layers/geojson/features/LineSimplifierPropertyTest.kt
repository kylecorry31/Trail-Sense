package com.kylecorry.trail_sense.shared.map_layers.ui.layers.geojson.features

import com.kylecorry.andromeda.geojson.GeoJsonPosition
import com.kylecorry.lynx.anyFloat
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyPair
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.sol.science.geography.projections.MercatorProjection
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.test_utils.anyCoordinate
import com.kylecorry.trail_sense.test_utils.anyCoordinateNear
import org.junit.jupiter.api.Test

/**
 * Removing points from map lines to draw them faster.
 * Generated: lines of 2 to 30 nearby points, with tolerances from 0 to 100 km.
 */
class LineSimplifierPropertyTest {

    // A wandering line: each point is within a degree of the last
    private fun anyLine() = anyValue {
        var last = anyCoordinate(maxLatitude = 80.0).value
        List(anyInt(2, 30).value) {
            last = anyCoordinateNear(last, 1.0).value
            GeoJsonPosition(last.longitude, last.latitude)
        }
    }

    private fun simplify(line: List<GeoJsonPosition>, tolerance: Float): List<Coordinate> {
        val bounds = CoordinateBounds.from(line.map { it.coordinate })
        return LineSimplifier.simplify(line, MercatorProjection(), tolerance, bounds)
    }

    private fun anyLineAndTolerance() = anyPair(anyLine(), anyFloat(0f, 100_000f))

    @Test
    fun `a simplified line keeps its ends`() {
        checkThat(anyLineAndTolerance()).satisfies { line, tolerance ->
            val simplified = simplify(line, tolerance)
            simplified.first() == line.first().coordinate && simplified.last() == line.last().coordinate
        }
    }

    @Test
    fun `a simplified line only uses the original points in their original order`() {
        checkThat(anyLineAndTolerance()).satisfies { line, tolerance ->
            val remaining = line.map { it.coordinate }.iterator()
            simplify(line, tolerance).all { point -> remaining.asSequence().any { it == point } }
        }
    }
}

package com.kylecorry.trail_sense.shared.map_layers.ui.layers.geojson.features

import com.kylecorry.andromeda.geojson.GeoJsonPosition
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseFloat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.everySample
import com.kylecorry.sol.science.geography.projections.MercatorProjection
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.test_utils.coordinate
import com.kylecorry.trail_sense.test_utils.coordinateNear
import org.junit.jupiter.api.Test
import kotlin.random.Random

/**
 * Removing points from map lines to draw them faster.
 * Generated: lines of 2 to 30 nearby points, with tolerances from 0 to 100 km.
 */
class LineSimplifierPropertyTest {

    // A wandering line: each point is within a degree of the last
    private fun Random.line(): List<GeoJsonPosition> {
        var last = coordinate(maxLatitude = 80.0)
        return List(edgeCaseInt(2..30)) {
            last = coordinateNear(last, 1.0)
            GeoJsonPosition(last.longitude, last.latitude)
        }
    }

    private fun simplify(line: List<GeoJsonPosition>, tolerance: Float): List<Coordinate> {
        val bounds = CoordinateBounds.from(line.map { it.coordinate })
        return LineSimplifier.simplify(line, MercatorProjection(), tolerance, bounds)
    }

    private fun Random.lineAndTolerance() = line() to edgeCaseFloat(0f, 100_000f)

    @Test
    fun `a simplified line keeps its ends`() {
        checkThat(everySample { lineAndTolerance() }).satisfies { (line, tolerance) ->
            val simplified = simplify(line, tolerance)
            simplified.first() == line.first().coordinate && simplified.last() == line.last().coordinate
        }
    }

    @Test
    fun `a simplified line only uses the original points in their original order`() {
        checkThat(everySample { lineAndTolerance() }).satisfies { (line, tolerance) ->
            val remaining = line.map { it.coordinate }.iterator()
            simplify(line, tolerance).all { point -> remaining.asSequence().any { it == point } }
        }
    }
}

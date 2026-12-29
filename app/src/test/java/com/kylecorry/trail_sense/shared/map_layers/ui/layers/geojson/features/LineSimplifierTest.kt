package com.kylecorry.trail_sense.shared.map_layers.ui.layers.geojson.features

import com.kylecorry.andromeda.geojson.GeoJsonPosition
import com.kylecorry.sol.science.geography.projections.MercatorProjection
import com.kylecorry.sol.units.Coordinate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LineSimplifierTest {
    @Test
    fun preservesDirectionAcrossTheDateLine() {
        for (direction in listOf(-1, 1)) {
            val line = (0..360 step 5).map {
                GeoJsonPosition(Coordinate.toLongitude(120.0 + direction * it), 80.0)
            }
            val simplified = LineSimplifier.simplify(line, MercatorProjection(), 1f)
            val steps = simplified.zipWithNext { a, b -> Coordinate.toLongitude(b.longitude - a.longitude) }
            assertTrue(steps.all { it * direction in 5.0..90.0 })
            assertEquals(360.0 * direction, steps.sum(), 0.0001)
        }
    }

    @Test
    fun shortStraightLineStillSimplifiesToItsEndpoints() {
        val line = (-40..40 step 5).map { GeoJsonPosition(it.toDouble(), 80.0) }
        val simplified = LineSimplifier.simplify(line, MercatorProjection(), 1f)
        assertEquals(listOf(line.first().coordinate, line.last().coordinate), simplified)
    }
}

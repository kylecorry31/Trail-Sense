package com.kylecorry.trail_sense.shared.map_layers.ui.layers.geojson.features

import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import kotlin.math.sin

class LineLabelPlacerTest {

    @ParameterizedTest
    @CsvSource(
        "42.36, -71.06",
        "42.36, 179.99",
        "-33.9, 151.2",
        "75, -71.06"
    )
    fun `labels stay in place when panning`(latitude: Double, longitude: Double) {
        val lines = getWindingLines(latitude, longitude)
        val radius = 0.04
        val start = LineLabelPlacer.getLabels(lines, around(latitude, longitude, radius), 14)
        assertEquals(lines.size, start.size)
        assertTrue(start.sumOf { it.size } > 5)

        for (step in 1..10) {
            val offset = radius * step / 47
            val view = around(latitude + offset, longitude + offset, radius)
            val moved = LineLabelPlacer.getLabels(lines, view, 14)
            assertEquals(lines.size, moved.size)
            start.zip(moved).forEach { (before, after) ->
                before.filter { view.contains(it.location) }.forEach { label ->
                    assertTrue(after.any { it.location.distanceTo(label.location) < 1f })
                }
            }
        }
    }

    @Test
    fun `places labels on the line`() {
        val line = listOf(Coordinate(42.0, -71.03), Coordinate(43.0, -71.03))
        val labels = LineLabelPlacer.getLabels(listOf(line), around(42.5, -71.0, 0.05), 14).first()

        assertTrue(labels.size in 3..8)
        labels.forEach {
            assertEquals(-71.03, it.location.longitude, 0.00001)
            assertTrue(it.next.latitude > it.location.latitude)
        }
    }

    @Test
    fun `skips labels that overlap`() {
        val lines = (0 until 20).map {
            listOf(Coordinate(42.0, -71.0 + it * 0.0002), Coordinate(43.0, -71.0 + it * 0.0002))
        }
        val labels = LineLabelPlacer.getLabels(lines, around(42.5, -71.0, 0.01), 14)

        assertTrue(labels.count { it.isNotEmpty() } in 1..5)
    }

    @Test
    fun `labels only the visible side of an antimeridian crossing`() {
        val line = listOf(Coordinate(0.0, 179.9), Coordinate(0.0, -179.9))
        val lines = listOf(line)
        val visible = LineLabelPlacer.getLabels(lines, around(0.0, 180.0, 0.05), 14).single()
        assertTrue(visible.any { kotlin.math.abs(it.location.longitude) > 179.99 })
        assertTrue(LineLabelPlacer.getLabels(lines, around(0.0, 0.0, 0.05), 14).single().isEmpty())
    }

    private fun getWindingLines(latitude: Double, longitude: Double): List<List<Coordinate>> {
        return (-5..5).map { line ->
            (-100..100).map {
                val x = it * 0.001
                Coordinate(
                    latitude + line * 0.01 + 0.004 * sin(x * 100),
                    Coordinate.toLongitude(longitude + x)
                )
            }
        }
    }

    private fun around(latitude: Double, longitude: Double, radius: Double): CoordinateBounds {
        return CoordinateBounds(
            latitude + radius,
            Coordinate.toLongitude(longitude + radius),
            latitude - radius,
            Coordinate.toLongitude(longitude - radius)
        )
    }
}

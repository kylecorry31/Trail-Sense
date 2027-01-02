package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.trail_maps.mapsforge

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.util.MercatorProjection
import kotlin.math.abs
import kotlin.math.hypot

internal class LabelPlacerTest {

    private val mapSize = MercatorProjection.getMapSize(14.toByte(), 256)
    private val textWidth = 60.0
    private val scale = 1.0

    @Test
    fun `places one label on a short straight line`() {
        val line = lineOf(0.0 to 0.0, 100.0 to 0.0)

        val segments = LabelPlacer.findLabelSegments(line, textWidth, scale, mapSize)

        assertEquals(1, segments.size)
    }

    @Test
    fun `places nothing when the line is shorter than the label`() {
        val line = lineOf(0.0 to 0.0, 40.0 to 0.0)

        val segments = LabelPlacer.findLabelSegments(line, textWidth, scale, mapSize)

        assertTrue(segments.isEmpty())
    }

    @Test
    fun `can fit label only when the line is long enough`() {
        val shortLine = lineOf(0.0 to 0.0, 40.0 to 0.0).toList()
        val windingLine = lineOf(0.0 to 0.0, 40.0 to 0.0, 40.0 to 50.0).toList()

        assertFalse(LabelPlacer.canFitLabel(shortLine, textWidth, scale, mapSize))
        assertTrue(LabelPlacer.canFitLabel(windingLine, textWidth, scale, mapSize))
    }

    @Test
    fun `spaces labels out along a long line`() {
        val line = lineOf(0.0 to 0.0, 1000.0 to 0.0)

        val segments = LabelPlacer.findLabelSegments(line, textWidth, scale, mapSize)

        assertTrue(segments.size > 1)
        val starts = segments.map { pixelX(it.first()) }
        assertTrue(starts.zipWithNext().all { (a, b) -> b - a > textWidth * 2 })
    }

    @Test
    fun `never places a label across a sharp corner`() {
        val line = lineOf(0.0 to 0.0, 60.0 to 0.0, 60.0 to 60.0)

        val segments = LabelPlacer.findLabelSegments(line, textWidth, scale, mapSize)

        assertTrue(segments.isEmpty())
    }

    @Test
    fun `places straight labels on both sides of a corner`() {
        val line = lineOf(0.0 to 0.0, 300.0 to 0.0, 300.0 to 300.0)

        val segments = LabelPlacer.findLabelSegments(line, textWidth, scale, mapSize)

        val horizontal = segments.count { isStraight(it) { point -> pixelY(point) } }
        val vertical = segments.count { isStraight(it) { point -> pixelX(point) } }
        assertEquals(segments.size, horizontal + vertical)
        assertTrue(horizontal > 0)
        assertTrue(vertical > 0)
    }

    @Test
    fun `segments are longer than the label`() {
        val line = lineOf(0.0 to 0.0, 500.0 to 0.0)

        val segments = LabelPlacer.findLabelSegments(line, textWidth, scale, mapSize)

        segments.forEach { segment ->
            val length = segment.toList().zipWithNext()
                .sumOf { (a, b) -> hypot(pixelX(b) - pixelX(a), pixelY(b) - pixelY(a)) }
            assertTrue(length > textWidth)
        }
    }

    private fun lineOf(vararg pixels: Pair<Double, Double>): Array<LatLong> {
        val originX = MercatorProjection.longitudeToPixelX(-71.0, mapSize)
        val originY = MercatorProjection.latitudeToPixelY(44.0, mapSize)
        return Array(pixels.size) {
            LatLong(
                MercatorProjection.pixelYToLatitude(originY + pixels[it].second, mapSize),
                MercatorProjection.pixelXToLongitude(originX + pixels[it].first, mapSize)
            )
        }
    }

    private fun isStraight(segment: Array<LatLong>, coordinate: (LatLong) -> Double): Boolean {
        val values = segment.map(coordinate)
        return values.all { abs(it - values.first()) < 0.01 }
    }

    private fun pixelX(point: LatLong) = MercatorProjection.longitudeToPixelX(point.longitude, mapSize)

    private fun pixelY(point: LatLong) = MercatorProjection.latitudeToPixelY(point.latitude, mapSize)
}

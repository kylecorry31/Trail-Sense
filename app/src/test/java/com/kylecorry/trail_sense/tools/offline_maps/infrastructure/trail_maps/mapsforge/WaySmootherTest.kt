package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.trail_maps.mapsforge

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.util.MercatorProjection
import kotlin.math.hypot

internal class WaySmootherTest {

    private val mapSize = MercatorProjection.getMapSize(14.toByte(), 256)

    @Test
    fun `leaves closed rings unchanged`() {
        val ring = lineOf(0.0 to 0.0, 100.0 to 0.0, 100.0 to 100.0, 0.0 to 0.0)

        assertSame(ring, WaySmoother.smooth(ring, mapSize))
    }

    @Test
    fun `leaves lines without an interior point unchanged`() {
        val line = lineOf(0.0 to 0.0, 100.0 to 0.0)

        assertSame(line, WaySmoother.smooth(line, mapSize))
    }

    @Test
    fun `removes jitter smaller than the tolerance`() {
        val line = lineOf(0.0 to 0.0, 100.0 to 0.5, 200.0 to -0.5, 300.0 to 0.0)

        val smoothed = WaySmoother.smooth(line, mapSize)

        assertEquals(2, smoothed.size)
    }

    @Test
    fun `keeps the endpoints in place`() {
        val line = lineOf(0.0 to 0.0, 100.0 to 0.5, 200.0 to 50.0, 300.0 to 0.0)

        val smoothed = WaySmoother.smooth(line, mapSize)

        assertTrue(distanceInPixels(line.first(), smoothed.first()) < 0.01)
        assertTrue(distanceInPixels(line.last(), smoothed.last()) < 0.01)
    }

    @Test
    fun `keeps sharp corners`() {
        val line = lineOf(0.0 to 0.0, 100.0 to 0.0, 100.0 to 100.0)
        val corner = line[1]

        val smoothed = WaySmoother.smooth(line, mapSize)

        assertEquals(3, smoothed.size)
        assertTrue(smoothed.any { distanceInPixels(it, corner) < 0.01 })
    }

    @Test
    fun `rounds shallow bends`() {
        val line = lineOf(0.0 to 0.0, 100.0 to 0.0, 200.0 to 50.0)
        val bend = line[1]

        val smoothed = WaySmoother.smooth(line, mapSize)

        assertTrue(smoothed.size > 3)
        assertTrue(smoothed.none { distanceInPixels(it, bend) < 0.01 })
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

    private fun distanceInPixels(first: LatLong, second: LatLong): Double {
        return hypot(
            MercatorProjection.longitudeToPixelX(first.longitude, mapSize) -
                    MercatorProjection.longitudeToPixelX(second.longitude, mapSize),
            MercatorProjection.latitudeToPixelY(first.latitude, mapSize) -
                    MercatorProjection.latitudeToPixelY(second.latitude, mapSize)
        )
    }
}

package com.kylecorry.trail_sense.tools.astronomy.ui.sky

import com.kylecorry.sol.science.astronomy.units.CelestialObservation
import com.kylecorry.sol.units.Bearing
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

internal class SkyProjectionTest {

    @Test
    fun theHorizonIsFlat() {
        val projection = SkyProjection(180f, 1000f, 100f, 90f, 700f, 10f)

        assertEquals(500f, projection.getX(position(180f, 0f)), 0.01f)
        for (azimuth in listOf(100f, 180f, 250f)) {
            assertEquals(700f, projection.getY(position(azimuth, 0f)), 0.01f)
        }
    }

    @Test
    fun hasStraightAxes() {
        val projection = SkyProjection(180f, 1000f, 100f, 90f, 700f, 10f)

        assertEquals(100f, projection.getY(position(90f, 90f)), 0.01f)
        assertEquals(projection.getX(position(90f, 0f)), projection.getX(position(90f, 60f)), 0.01f)
        assertEquals(760f, projection.getY(position(180f, -6f)), 0.01f)
    }

    @ParameterizedTest
    @ValueSource(floats = [60f, 76f, 90f])
    fun theHighestAltitudeIsAtTheTop(altitude: Float) {
        val projection = SkyProjection(180f, 1000f, 100f, altitude, 700f, 10f)

        assertEquals(100f, projection.getY(position(180f, altitude)), 0.01f)
        assertTrue(projection.getY(position(180f, 90f)) <= 100f)
    }

    @ParameterizedTest
    @ValueSource(floats = [3f, 6.67f, 10f, 25f])
    fun isSmoothAcrossTheHorizon(horizonPixelsPerDegree: Float) {
        val projection = SkyProjection(180f, 1000f, 100f, 90f, 700f, horizonPixelsPerDegree)
        val heights = (-180..900).map { -projection.getY(position(180f, it / 10f)) }
        val steps = heights.zipWithNext { a, b -> b - a }

        assertTrue(steps.all { it > 0 })
        steps.zipWithNext { a, b -> assertEquals(1f, b / a, 0.02f) }
    }

    @Test
    fun wrapsAroundNorth() {
        val projection = SkyProjection(350f, 1000f, 100f, 90f, 700f, 10f)

        assertTrue(projection.getX(position(10f, 0f)) > 500f)
        assertTrue(projection.getX(position(330f, 0f)) < 500f)
        assertFalse(projection.isInFront(position(170f, 0f)))
    }

    private fun position(azimuth: Float, altitude: Float): CelestialObservation {
        return CelestialObservation(Bearing.from(azimuth), altitude)
    }
}

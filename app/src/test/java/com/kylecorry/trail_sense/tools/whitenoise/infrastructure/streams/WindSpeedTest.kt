package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

class WindSpeedTest {

    @Test
    fun `wind mostly blows at its usual speed`() {
        val speeds = speedsOver(minutes = 30, seed = 1).sorted()

        assertEquals(1f, speeds[speeds.size / 2], 0.05f)
        assertTrue(speeds.first() >= 0.55f)
    }

    @Test
    fun `wind gusts and dies down`() {
        val speeds = speedsOver(minutes = 10, seed = 2)

        assertTrue(speeds.max() > 1.2f)
        assertTrue(speeds.min() < 0.85f)
    }

    @Test
    fun `wind is strong only a fraction of the time`() {
        val speeds = speedsOver(minutes = 30, seed = 3)

        val strong = speeds.count { it > 1.2f } / speeds.size.toFloat()

        assertTrue(strong < 0.25f)
    }

    private fun speedsOver(minutes: Int, seed: Int): List<Float> {
        val wind = WindSpeed(Random(seed), WhiteNoiseSource(seed))
        val step = 0.01f
        return List((minutes * 60 / step).toInt()) {
            wind.advance(step)
            wind.value
        }
    }
}

package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SynthUtilsTest {

    @Test
    fun `interpolates between values and fades to zero past the ends`() {
        val values = floatArrayOf(2f, 4f, 8f)

        assertEquals(2f, values.interpolate(0f))
        assertEquals(6f, values.interpolate(1.5f))
        assertEquals(8f, values.interpolate(2f))
        assertEquals(1f, values.interpolate(-0.5f))
        assertEquals(4f, values.interpolate(2.5f))
        assertEquals(0f, values.interpolate(3f))
    }

    @Test
    fun `converts decibels`() {
        assertEquals(10f, decibelsToAmplitude(20f), 0.001f)
        assertEquals(10f, decibelsToPower(10f), 0.001f)
    }
}

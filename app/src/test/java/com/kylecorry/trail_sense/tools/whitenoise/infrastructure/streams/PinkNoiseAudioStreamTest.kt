package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.math.sqrt

internal class PinkNoiseAudioStreamTest {

    @Test
    fun `keeps the loudness of the original pink noise`() {
        val stream = PinkNoiseAudioStream()

        val samples = FloatArray(60 * 44100) { stream.next(44100) }

        val rms = sqrt(samples.sumOf { (it * it).toDouble() } / samples.size)
        assertEquals(0.18, rms, 0.005)
    }
}

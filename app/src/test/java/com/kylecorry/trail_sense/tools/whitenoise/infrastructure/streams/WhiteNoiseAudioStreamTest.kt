package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.math.sqrt

internal class WhiteNoiseAudioStreamTest {

    @Test
    fun `keeps white noise centered and at unit RMS`() {
        val stream = WhiteNoiseAudioStream(42)
        var sum = 0.0
        var power = 0.0
        repeat(SAMPLES) {
            val sample = stream.next(44100).toDouble()
            sum += sample
            power += sample * sample
        }

        assertEquals(0.0, sum / SAMPLES, 0.01)
        assertEquals(1.0, sqrt(power / SAMPLES), 0.01)
    }

    private companion object {
        const val SAMPLES = 100000
    }
}

package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.math.sqrt

internal class BrownNoiseAudioStreamTest {

    @ParameterizedTest
    @ValueSource(ints = [22050, 44100, 48000, 96000])
    fun `keeps the same loudness at any sample rate`(sampleRate: Int) {
        val stream = BrownNoiseAudioStream()

        val samples = FloatArray(30 * sampleRate) { stream.next(sampleRate) }

        val rms = sqrt(samples.sumOf { (it * it).toDouble() } / samples.size)
        assertEquals(0.0995, rms, 0.004)
    }

    @ParameterizedTest
    @ValueSource(ints = [22050, 44100, 48000, 96000])
    fun `changes at the same speed at any sample rate`(sampleRate: Int) {
        val stream = BrownNoiseAudioStream()
        val samples = FloatArray(30 * sampleRate) { stream.next(sampleRate) }

        val lag = sampleRate / 1000
        var together = 0.0
        var total = 0.0
        for (i in lag until samples.size) {
            together += samples[i] * samples[i - lag]
            total += samples[i] * samples[i]
        }

        assertEquals(0.42, together / total, 0.03)
    }
}

package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

internal class MixedSampleStreamTest {

    @Test
    fun addsMonoSoundsToBothSidesOfAStereoMix() {
        val mix = MixedSampleStream(listOf(Mono(0.1f) to 1f, Stereo(0.2f, -0.3f) to 1f))

        assertEquals(2, mix.channelCount)
        assertEquals(0.3f, mix.next(SAMPLE_RATE), 0.0001f)
        assertEquals(-0.2f, mix.next(SAMPLE_RATE), 0.0001f)
    }

    @Test
    fun keepsLoudMixesWithinRange() {
        val mix = MixedSampleStream(listOf(Mono(1f) to 3f, Mono(-1f) to 0.5f))

        val sample = mix.next(SAMPLE_RATE)

        assertTrue(sample > 0.8f && sample <= 1f)
    }

    @Test
    fun changesGainsGraduallyToAvoidClicks() {
        val mix = MixedSampleStream(listOf(Mono(0.5f) to 1f))

        mix.setGains(listOf(0f))
        val samples = FloatArray(SAMPLE_RATE) { mix.next(SAMPLE_RATE) }

        assertTrue((1 until samples.size).all { abs(samples[it] - samples[it - 1]) < 0.001f })
        assertEquals(0f, samples.last(), 0.0001f)
    }

    private class Mono(private val value: Float) : SampleStream {
        override fun next(sampleRate: Int) = value
    }

    private class Stereo(private val leftValue: Float, private val rightValue: Float) : StereoSampleStream() {
        override fun nextFrame(sampleRate: Int) {
            left = leftValue
            right = rightValue
        }
    }

    private companion object {
        const val SAMPLE_RATE = 44100
    }
}

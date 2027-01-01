package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

internal class MixedSampleStreamTest {

    @Test
    fun `adds mono sounds to both sides of a stereo mix`() {
        val mix = MixedSampleStream(arrayOf(Mono(0.1f), Stereo(0.2f, -0.3f)), listOf(1f, 1f))

        assertEquals(2, mix.channelCount)
        assertEquals(0.3f, mix.next(SAMPLE_RATE), 0.0001f)
        assertEquals(-0.2f, mix.next(SAMPLE_RATE), 0.0001f)
    }

    @Test
    fun `stereo gains fade once per frame across blocks`() {
        val mix = MixedSampleStream(arrayOf(Stereo(0.2f, -0.2f), Mono(0.1f)), listOf(1f, 1f))
        repeat(7) { mix.next(SAMPLE_RATE) }
        mix.setGains(listOf(0f, 1f))
        var previous = mix.next(SAMPLE_RATE)
        repeat(SAMPLE_RATE) {
            val left = mix.next(SAMPLE_RATE)
            val right = mix.next(SAMPLE_RATE)
            assertEquals(0.2f, left + right, 0.00001f)
            assertTrue(abs(right - previous) < 0.001f)
            previous = right
        }
        assertEquals(0.1f, previous, 0.0001f)
    }

    @Test
    fun `keeps loud mixes within range`() {
        val mix = MixedSampleStream(arrayOf(Mono(1f), Mono(-1f)), listOf(3f, 0.5f))

        val sample = mix.next(SAMPLE_RATE)

        assertTrue(sample > 0.8f && sample <= 1f)
    }

    @Test
    fun `changes gains gradually to avoid clicks`() {
        val mix = MixedSampleStream(arrayOf(Mono(0.5f)), listOf(1f))

        mix.setGains(listOf(0f))
        val samples = FloatArray(SAMPLE_RATE) { mix.next(SAMPLE_RATE) }

        assertTrue((1 until samples.size).all { abs(samples[it] - samples[it - 1]) < 0.001f })
        assertEquals(0f, samples.last(), 0.0001f)
    }

    @Test
    fun `muted layer stops synthesizing after fading and resumes smoothly`() {
        val sound = CountingStream()
        val mix = MixedSampleStream(arrayOf(sound, Mono(0.1f)), listOf(1f, 1f))
        assertEquals(0.6f, mix.next(SAMPLE_RATE))

        mix.setGains(listOf(0f, 1f))
        repeat(SAMPLE_RATE) { mix.next(SAMPLE_RATE) }
        val calls = sound.calls
        repeat(1024) { assertEquals(0.1f, mix.next(SAMPLE_RATE)) }
        assertEquals(calls, sound.calls)

        mix.setGains(listOf(1f, 1f))
        var previous = 0.1f
        repeat(SAMPLE_RATE) {
            val sample = mix.next(SAMPLE_RATE)
            assertTrue(abs(sample - previous) < 0.001f)
            previous = sample
        }
        assertEquals(0.6f, previous, 0.0001f)
    }

    @Test
    fun `unmuting between channels waits for the next frame`() {
        val mix = MixedSampleStream(arrayOf(Stereo(0.4f, -0.4f)), listOf(0f))
        assertEquals(0f, mix.next(SAMPLE_RATE))
        mix.setGains(listOf(1f))
        assertEquals(0f, mix.next(SAMPLE_RATE))
        val left = mix.next(SAMPLE_RATE)
        assertTrue(left > 0f)
        assertEquals(-left, mix.next(SAMPLE_RATE))
    }

    @Test
    fun `a silent single sound does no synthesis`() {
        val sound = CountingStream()
        val mix = MixedSampleStream(arrayOf(sound), listOf(0f))
        repeat(1024) { assertEquals(0f, mix.next(SAMPLE_RATE)) }
        assertEquals(0, sound.calls)
        mix.setGains(listOf(1f))
        repeat(SAMPLE_RATE) { mix.next(SAMPLE_RATE) }
        assertEquals(0.5f, mix.next(SAMPLE_RATE), 0.0001f)
    }

    private class CountingStream : SampleStream {
        var calls = 0

        override fun next(sampleRate: Int): Float {
            calls++
            return 0.5f
        }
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

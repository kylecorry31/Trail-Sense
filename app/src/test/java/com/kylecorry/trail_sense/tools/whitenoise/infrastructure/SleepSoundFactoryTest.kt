package com.kylecorry.trail_sense.tools.whitenoise.infrastructure

import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams.SampleStream
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource
import kotlin.math.abs

internal class SleepSoundFactoryTest {

    private val factory = SleepSoundFactory()

    @ParameterizedTest
    @EnumSource(SleepSound::class)
    fun playsEverySoundWithinRange(sound: SleepSound) {
        val stream = factory.getSleepSounds(listOf(sound), listOf(0.5f))

        val samples = read(stream, seconds = 60)

        assertTrue(samples.all { it.isFinite() && abs(it) <= 1f })
        assertTrue(samples.any { abs(it) > 0.01f })
    }

    @ParameterizedTest
    @CsvSource("0, 0", "0.25, 0.25", "0.5, 1", "0.75, 1.5", "1, 2")
    fun scalesTheGainWithTheVolume(volume: Float, expectedMultiple: Float) {
        for (sound in SleepSound.entries) {
            val balanced = factory.getGains(listOf(sound), listOf(0.5f)).single()

            val gain = factory.getGains(listOf(sound), listOf(volume)).single()

            assertEquals(balanced * expectedMultiple, gain, 0.0001f, sound.name)
        }
    }

    @ParameterizedTest
    @CsvSource("0, 0", "0.5, 0.25", "1, 1")
    fun scalesEverySoundWithTheOverallVolume(overallVolume: Float, expectedMultiple: Float) {
        val sounds = listOf(SleepSound.Rain, SleepSound.Wind)
        val fullGains = factory.getGains(sounds, listOf(0.5f, 0.75f))

        val gains = factory.getGains(sounds, listOf(0.5f, 0.75f), overallVolume)

        assertEquals(fullGains.map { it * expectedMultiple }, gains)
    }

    @ParameterizedTest
    @EnumSource(SleepSound::class)
    fun rarelyNeedsLimitingAtFullVolume(sound: SleepSound) {
        val stream = factory.getSleepSounds(listOf(sound), listOf(1f))

        val samples = read(stream, seconds = 60)

        val limited = samples.count { abs(it) > LIMITER_KNEE }
        assertTrue(limited < samples.size * 0.01f, "Limited ${100f * limited / samples.size}%")
    }

    @Test
    fun givesEachSoundOfAMixItsOwnNoise() {
        val alone = read(factory.getSleepSounds(listOf(SleepSound.Rain), listOf(0.5f)), seconds = 1)

        val mix = read(
            factory.getSleepSounds(listOf(SleepSound.Rain, SleepSound.Rain), listOf(0.5f, 0.5f)),
            seconds = 1
        )

        val largestDifferenceFromACopy = alone.indices.maxOf { abs(mix[it] - 2 * alone[it]) }
        assertTrue(largestDifferenceFromACopy > 0.05f)
    }

    private fun read(stream: SampleStream, seconds: Int): FloatArray {
        return FloatArray(seconds * SAMPLE_RATE * stream.channelCount) { stream.next(SAMPLE_RATE) }
    }

    private companion object {
        const val SAMPLE_RATE = 44100
        const val LIMITER_KNEE = 0.8f
    }
}

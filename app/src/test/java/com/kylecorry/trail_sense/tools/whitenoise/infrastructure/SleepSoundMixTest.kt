package com.kylecorry.trail_sense.tools.whitenoise.infrastructure

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

internal class SleepSoundMixTest {

    private val volumes = mapOf(SleepSound.Rain to 0.7f, SleepSound.Fan to 0.2f)

    @ParameterizedTest
    @CsvSource(
        "'Rain,Fan', 0.7, 0.2, true",
        "'Fan,Rain', 0.7, 0.2, true",
        "'Rain,Fan', 0.6, 0.2, false",
        "'Rain', 0.7, 0.2, false",
        "'Rain,Fan,Wind', 0.7, 0.2, false"
    )
    fun `matches the same sounds and volumes`(sounds: String, rain: Float, fan: Float, expected: Boolean) {
        val mix = SleepSoundMix(1, "Mine", volumes)
        val current = mapOf(SleepSound.Rain to rain, SleepSound.Fan to fan)

        val matches = mix.matches(sounds.split(",").map { SleepSound.valueOf(it) }) {
            current[it] ?: 0.5f
        }

        assertEquals(expected, matches)
    }

    @Test
    fun `ignores the volume of a sound playing alone`() {
        val mix = SleepSoundMix(1, "Mine", mapOf(SleepSound.Rain to 0.7f))

        assertTrue(mix.matches(listOf(SleepSound.Rain)) { 0.1f })
        assertFalse(mix.matches(listOf(SleepSound.Fan)) { 0.7f })
    }
}

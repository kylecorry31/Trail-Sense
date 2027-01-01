package com.kylecorry.trail_sense.tools.whitenoise.infrastructure

import com.kylecorry.trail_sense.settings.migrations.InMemoryPreferences
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

internal class WhiteNoiseServiceTest {

    private val prefs = InMemoryPreferences()

    @ParameterizedTest
    @ValueSource(strings = ["", "99", "not a sound"])
    fun `plays pink noise when no known sound is selected`(stored: String) {
        prefs.putString("cache_sleep_sound_ids", stored)

        assertEquals(listOf(SleepSound.PinkNoise), WhiteNoiseService.getSelectedSounds(prefs))
    }

    @Test
    fun `starts at full overall volume`() {
        assertEquals(1f, WhiteNoiseService.getOverallVolume(prefs))
    }

    @Test
    fun `remembers the selected sounds`() {
        val sounds = listOf(SleepSound.Rain, SleepSound.Thunder)

        WhiteNoiseService.setSelectedSounds(prefs, sounds)

        assertEquals(sounds, WhiteNoiseService.getSelectedSounds(prefs))
    }
}

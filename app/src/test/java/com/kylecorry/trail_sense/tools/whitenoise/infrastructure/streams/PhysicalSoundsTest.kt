package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.SleepSound
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.SleepSoundFactory
import kotlin.math.abs
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

class PhysicalSoundsTest {

    @ParameterizedTest
    @EnumSource(SleepSound::class)
    fun `each sound stays audible and within range at common sample rates`(sound: SleepSound) {
        for (sampleRate in listOf(22050, 44100, 48000)) {
            val stream = SleepSoundFactory().getSleepSounds(listOf(sound), listOf(0.5f))
            val seconds = if (sampleRate == 44100) 60 else 20
            val samples = seconds * sampleRate * stream.channelCount
            val description = "$sound at $sampleRate Hz"
            var loud = 0
            var heard = false
            repeat(samples) {
                val sample = stream.next(sampleRate)
                assertTrue(abs(sample) <= 1f, description)
                if (abs(sample) > 0.95f) loud++
                if (abs(sample) > 0.01f) heard = true
            }
            assertTrue(heard, description)
            assertTrue(loud < samples / 1000, "$description clipped $loud samples")
        }
    }

}

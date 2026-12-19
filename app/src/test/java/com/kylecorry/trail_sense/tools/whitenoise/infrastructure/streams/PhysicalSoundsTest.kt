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
    fun staysStableAndUnclippedAtCommonSampleRates(sound: SleepSound) {
        for (sampleRate in listOf(22050, 44100, 48000)) {
            val stream = SleepSoundFactory().getSleepSounds(listOf(sound), listOf(0.5f))
            val samples = 20 * sampleRate * stream.channelCount
            val description = "$sound at $sampleRate Hz"
            var loud = 0
            var heard = false
            repeat(samples) {
                val sample = stream.next(sampleRate)
                assertTrue(sample.isFinite(), description)
                if (abs(sample) > 0.95f) loud++
                if (sample != 0f) heard = true
            }
            assertTrue(heard, description)
            assertTrue(loud < samples / 1000, "$description clipped $loud samples")
        }
    }

}

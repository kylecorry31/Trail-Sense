package com.kylecorry.trail_sense.tools.whitenoise.infrastructure

import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams.BrownNoiseAudioStream
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams.CampfireAudioStream
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams.CricketsAudioStream
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams.FanNoiseAudioStream
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams.KatydidAudioStream
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams.MixedSampleStream
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams.NightInsectsAudioStream
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams.OceanWavesAudioStream
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams.PinkNoiseAudioStream
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams.RainAudioStream
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams.SampleStream
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams.StreamAudioStream
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams.ThunderAudioStream
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams.WhiteNoiseAudioStream
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams.WindAudioStream

class SleepSoundFactory {

    /**
     * @param volumes see getGains
     * @param overallVolume see getGains
     */
    fun getSleepSounds(
        sleepSounds: List<SleepSound>,
        volumes: List<Float>,
        overallVolume: Float = 1f
    ): MixedSampleStream {
        val gains = getGains(sleepSounds, volumes, overallVolume)
        val layers = sleepSounds.mapIndexed { index, sound ->
            // WHY: Streams with the same seed make the same noise, which is heard as interference when mixed
            getStream(sound, index * SEED_SPACING) to gains[index]
        }
        return MixedSampleStream(layers)
    }

    /**
     * @param volumes the user's volume for each sound, from 0 (silent) to 1 (twice as strong), where 0.5
     * is the balanced default
     * @param overallVolume the user's volume for all of the sounds together, from 0 (silent) to 1
     */
    fun getGains(
        sleepSounds: List<SleepSound>,
        volumes: List<Float>,
        overallVolume: Float = 1f
    ): List<Float> {
        val overallMultiplier = overallVolume * overallVolume
        return sleepSounds.mapIndexed { index, sound ->
            getBalancingGain(sound) * getVolumeMultiplier(volumes[index]) * overallMultiplier
        }
    }

    private fun getVolumeMultiplier(volume: Float): Float {
        val relative = volume * 2f
        // WHY: Squaring gives fine control when quiet, but above the default it would make sounds clip
        return if (relative < 1f) relative * relative else relative
    }

    private fun getBalancingGain(sleepSound: SleepSound): Float {
        return when (sleepSound) {
            SleepSound.WhiteNoise -> 0.13f
            SleepSound.PinkNoise -> 0.55f
            SleepSound.BrownNoise -> 1.35f
            SleepSound.Crickets -> 1.75f
            SleepSound.OceanWaves -> 0.8f
            SleepSound.Fan -> 1.4f
            SleepSound.Campfire -> 1.8f
            SleepSound.Rain -> 0.74f
            SleepSound.Thunder -> 1.3f
            SleepSound.LowInsects -> 1f
            SleepSound.HighInsects -> 0.9f
            SleepSound.Katydids -> 0.45f
            SleepSound.Wind -> 1.15f
            SleepSound.Stream -> 0.85f
        }
    }

    private fun getStream(sleepSound: SleepSound, seed: Int): SampleStream {
        return when (sleepSound) {
            SleepSound.WhiteNoise -> WhiteNoiseAudioStream(seed)
            SleepSound.PinkNoise -> PinkNoiseAudioStream(seed)
            SleepSound.BrownNoise -> BrownNoiseAudioStream(seed)
            SleepSound.Crickets -> CricketsAudioStream(seed)
            SleepSound.OceanWaves -> OceanWavesAudioStream(seed)
            SleepSound.Fan -> FanNoiseAudioStream(seed)
            SleepSound.Campfire -> CampfireAudioStream(seed)
            SleepSound.Rain -> RainAudioStream(seed)
            SleepSound.Thunder -> ThunderAudioStream(seed)
            SleepSound.LowInsects -> NightInsectsAudioStream(NightInsectsAudioStream.Setting.Low, seed)
            SleepSound.HighInsects -> NightInsectsAudioStream(NightInsectsAudioStream.Setting.High, seed)
            SleepSound.Katydids -> KatydidAudioStream(seed)
            SleepSound.Wind -> WindAudioStream(seed)
            SleepSound.Stream -> StreamAudioStream(seed)
        }
    }

    private companion object {
        const val SEED_SPACING = 1000
    }
}

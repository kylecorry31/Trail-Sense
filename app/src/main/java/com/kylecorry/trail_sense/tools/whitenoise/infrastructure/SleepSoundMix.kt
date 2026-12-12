package com.kylecorry.trail_sense.tools.whitenoise.infrastructure

import com.kylecorry.trail_sense.shared.data.Identifiable
import kotlin.math.abs

private const val SAME_VOLUME_TOLERANCE = 0.001f

data class SleepSoundMix(
    override val id: Long,
    val name: String,
    val volumes: Map<SleepSound, Float>
) : Identifiable {

    fun matches(sounds: List<SleepSound>, getVolume: (SleepSound) -> Float): Boolean {
        if (sounds.toSet() != volumes.keys) {
            return false
        }

        // WHY: A sound playing alone has no volume of its own
        return sounds.size == 1 || volumes.all { (sound, volume) ->
            abs(getVolume(sound) - volume) < SAME_VOLUME_TOLERANCE
        }
    }
}

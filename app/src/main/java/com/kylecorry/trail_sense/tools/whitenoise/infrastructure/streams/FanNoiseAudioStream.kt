package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.PI
import kotlin.math.sin

class FanNoiseAudioStream(seed: Int = 0) : SampleStream {
    private val brownNoise = BrownNoiseAudioStream(seed)
    private var time = 0.0

    override fun next(sampleRate: Int): Float {
        val hum = hum(time)
        time += 1 / sampleRate.toDouble()
        return 0.85f * brownNoise.next(sampleRate) + 0.15f * hum
    }

    private fun hum(seconds: Double): Float {
        val phase = 2 * PI * HUM_HZ * seconds
        return ((sin(phase) + sin(2 * phase) / 2 + sin(3 * phase) / 4) / 1.75).toFloat()
    }

    private companion object {
        const val HUM_HZ = 100.0
    }
}

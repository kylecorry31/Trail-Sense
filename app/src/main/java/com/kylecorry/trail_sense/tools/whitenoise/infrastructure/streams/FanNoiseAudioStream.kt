package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

class FanNoiseAudioStream(seed: Int = 0) : SampleStream {
    private val brownNoise = BrownNoiseAudioStream(seed)
    private val hum = SineOscillator(HUM_HERTZ)
    private val secondHarmonic = SineOscillator(2 * HUM_HERTZ)
    private val thirdHarmonic = SineOscillator(3 * HUM_HERTZ)

    override fun next(sampleRate: Int): Float {
        return 0.85f * brownNoise.next(sampleRate) + 0.15f * motor(sampleRate)
    }

    private fun motor(sampleRate: Int): Float {
        val harmonics = hum.next(sampleRate) +
                secondHarmonic.next(sampleRate) / 2 +
                thirdHarmonic.next(sampleRate) / 4
        return harmonics / 1.75f
    }

    private companion object {
        const val HUM_HERTZ = 100f
    }
}

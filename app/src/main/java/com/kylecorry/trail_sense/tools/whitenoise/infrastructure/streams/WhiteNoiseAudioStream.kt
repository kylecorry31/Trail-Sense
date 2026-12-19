package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

class WhiteNoiseAudioStream(seed: Int = 0) : SampleStream {
    private val noise = WhiteNoiseSource(seed)

    override fun next(sampleRate: Int): Float {
        return noise.nextUnitVariance()
    }
}

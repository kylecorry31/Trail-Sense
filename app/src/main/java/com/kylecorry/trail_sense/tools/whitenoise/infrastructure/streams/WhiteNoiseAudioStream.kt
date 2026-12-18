package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

class WhiteNoiseAudioStream(seed: Int = 0) : SampleStream {
    private val noise = WhiteNoiseSource(seed)

    override fun next(sampleRate: Int): Float {
        // WHY: Three uniform draws have unit variance and avoid a Gaussian transform per sample
        return noise.next() + noise.next() + noise.next()
    }
}

package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

class BrownNoiseAudioStream(seed: Int = 0) : SampleStream {
    // WHY: A brown spectrum which flattens out below the corner keeps the noise from drifting out of range
    private val noise = LowPassNoise(seed, FLAT_BELOW_HERTZ)

    override fun next(sampleRate: Int): Float {
        return noise.next(sampleRate) * RMS
    }

    private companion object {
        const val FLAT_BELOW_HERTZ = 139f
        const val RMS = 0.0995f
    }
}

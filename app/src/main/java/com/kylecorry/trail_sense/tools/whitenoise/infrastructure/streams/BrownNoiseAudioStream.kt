package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

class BrownNoiseAudioStream(seed: Int = 0) : SampleStream {
    private val whiteNoise = WhiteNoiseAudioStream(seed)
    private var brown = 0.0f

    override fun next(sampleRate: Int): Float {
        val white = whiteNoise.next(sampleRate)
        brown += white * 0.02f
        // WHY: Leaky integration keeps the brown noise from drifting out of range
        brown /= 1.02f
        return brown
    }
}

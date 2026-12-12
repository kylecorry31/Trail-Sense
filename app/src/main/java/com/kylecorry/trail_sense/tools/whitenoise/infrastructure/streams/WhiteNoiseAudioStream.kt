package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.random.nextGaussian
import kotlin.random.Random

class WhiteNoiseAudioStream(seed: Int = 0) : SampleStream {
    private val random = Random(seed)

    override fun next(sampleRate: Int): Float {
        return random.nextGaussian().toFloat()
    }
}

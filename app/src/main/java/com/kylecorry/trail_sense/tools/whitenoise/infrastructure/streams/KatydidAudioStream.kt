package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.random.Random

class KatydidAudioStream(seed: Int = 0) : StereoSampleStream() {

    private val call = KatydidCall(Random(seed))

    override fun nextFrame(sampleRate: Int) {
        setPanned(call.next(sampleRate) * GAIN, call.pan)
    }

    private companion object {
        const val GAIN = 19.8f
    }
}

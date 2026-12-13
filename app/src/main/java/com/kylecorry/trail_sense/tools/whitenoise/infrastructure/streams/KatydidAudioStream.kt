package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.random.Random

class KatydidAudioStream(seed: Int = 0) : StereoSampleStream() {

    private val call = KatydidCall(Random(seed))
    private val noise = CallNoise(call, seed + 1)

    override fun nextFrame(sampleRate: Int) {
        setPanned(noise.nextMono(sampleRate), call.pan)
    }

    private class CallNoise(private val call: KatydidCall, seed: Int) :
        SpectralSampleStream(seed, BLOCK_SIZE) {

        override fun fillSpectrum(sampleRate: Int) {
            call.advance(hop / sampleRate.toFloat())
            addBands(sampleRate, call.amplitudes, KatydidCall.LOWEST_CENTER_HERTZ, KatydidCall.BAND_HERTZ, GAIN)
        }
    }

    companion object {
        // WHY: About 6 ms, which is short enough to follow the start of a pulse
        private const val BLOCK_SIZE = 256
        private const val GAIN = 0.04f
    }
}

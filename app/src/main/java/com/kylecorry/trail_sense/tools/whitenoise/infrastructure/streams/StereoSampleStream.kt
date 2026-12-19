package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

abstract class StereoSampleStream : SampleStream {

    final override val channelCount = 2

    protected var left = 0f
    protected var right = 0f
    private var isRight = false

    final override fun next(sampleRate: Int): Float {
        if (isRight) {
            isRight = false
            return right
        }
        isRight = true
        nextFrame(sampleRate)
        return left
    }

    protected abstract fun nextFrame(sampleRate: Int)

    internal fun addTo(samples: FloatArray, sampleRate: Int, gain: Float) {
        for (i in samples.indices step 2) {
            nextFrame(sampleRate)
            samples[i] += left * gain
            samples[i + 1] += right * gain
        }
    }

    protected fun setPanned(sample: Float, pan: Pan) {
        silence()
        addPanned(sample, pan)
    }

    protected fun addPanned(sample: Float, pan: Pan) {
        left += sample * pan.left
        right += sample * pan.right
    }

    protected fun silence() {
        left = 0f
        right = 0f
    }
}

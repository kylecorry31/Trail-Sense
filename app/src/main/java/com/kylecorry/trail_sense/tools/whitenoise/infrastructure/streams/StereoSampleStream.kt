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

    protected fun setPanned(sample: Float, pan: Pan) {
        left = sample * pan.left
        right = sample * pan.right
    }
}

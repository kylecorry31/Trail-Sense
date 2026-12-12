package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

interface SampleStream {
    /**
     * When 2, next() returns the left and right samples of each frame alternately
     */
    val channelCount: Int
        get() = 1

    fun next(sampleRate: Int): Float
}

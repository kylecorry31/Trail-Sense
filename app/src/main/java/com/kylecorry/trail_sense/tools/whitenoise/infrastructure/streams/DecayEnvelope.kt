package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.exp

/**
 * A level which fades out, such as the ring of something struck
 */
class DecayEnvelope {
    var level = 0f
        private set
    private var keptPerFrame = 0f

    /**
     * @param seconds the time for the level to fall to about a third
     */
    fun start(level: Float, seconds: Float, sampleRate: Int) {
        this.level = level
        keptPerFrame = exp(-1f / (sampleRate * seconds))
    }

    /**
     * @return the level of this frame
     */
    fun next(): Float {
        val current = level
        level *= keptPerFrame
        return current
    }
}

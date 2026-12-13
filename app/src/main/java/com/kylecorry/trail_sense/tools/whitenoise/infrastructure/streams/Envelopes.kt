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

/**
 * A level which speeds up into a peak and then fades away, such as a rumble of thunder
 */
class AttackDecayEnvelope {
    private var startTime = 0f
    private var peak = 0f
    private var attackSeconds = 0f
    private var decaySeconds = 0f

    fun set(startTime: Float, peak: Float, attackSeconds: Float, decaySeconds: Float) {
        this.startTime = startTime
        this.peak = peak
        this.attackSeconds = attackSeconds
        this.decaySeconds = decaySeconds
    }

    /**
     * @param time in seconds, on the same clock as the start time
     */
    fun level(time: Float): Float {
        val age = time - startTime
        return when {
            age <= 0f -> 0f
            age < attackSeconds -> peak * (age / attackSeconds) * (age / attackSeconds)
            else -> peak * exp(-(age - attackSeconds) / decaySeconds)
        }
    }
}

/**
 * Rises from silence to full level, which keeps the start of a sound from clicking
 */
class AttackRamp {
    private var level = 0f
    private var step = 0f

    fun start(seconds: Float, sampleRate: Int) {
        level = 0f
        step = 1f / (seconds * sampleRate)
    }

    /**
     * @return the level of this frame
     */
    fun next(): Float {
        level = (level + step).coerceAtMost(1f)
        return level
    }
}

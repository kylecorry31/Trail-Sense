package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.random.Random

/**
 * Runs slow changes every few frames, as they are too costly to run on every frame
 */
class ControlClock {
    private var countdown = 0

    /**
     * @return the seconds since the last step when a step is due, otherwise 0
     */
    fun tick(sampleRate: Int): Float {
        val isDue = countdown == 0
        if (isDue) {
            countdown = FRAMES
        }
        countdown--
        return if (isDue) FRAMES / sampleRate.toFloat() else 0f
    }

    private companion object {
        const val FRAMES = 64
    }
}

/**
 * Calls the action with the seconds since the last step, when a step is due
 */
inline fun ControlClock.onStep(sampleRate: Int, action: (seconds: Float) -> Unit) {
    val seconds = tick(sampleRate)
    if (seconds > 0f) {
        action(seconds)
    }
}

/**
 * Something which happens at random moments, this often on average, timed to the sample
 */
class RandomEvents(private val random: Random) {
    private var samplesUntilNext = 0

    /**
     * @return true on the samples on which it happens
     */
    fun isDue(timesPerSecond: Float, sampleRate: Int): Boolean {
        if (--samplesUntilNext > 0) {
            return false
        }
        samplesUntilNext = random.nextWaitSamples(timesPerSecond, sampleRate)
        return true
    }

    /**
     * Makes it happen on the next sample
     */
    fun restart() {
        samplesUntilNext = 0
    }
}

class Countdown(private var remaining: Float = 0f) {
    val isDone: Boolean
        get() = remaining <= 0f

    /**
     * @return true only on the step in which the countdown finishes
     */
    fun advance(seconds: Float): Boolean {
        val wasRunning = !isDone
        remaining -= seconds
        return wasRunning && isDone
    }

    fun restart(seconds: Float) {
        remaining = seconds
    }
}

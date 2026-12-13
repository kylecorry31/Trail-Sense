package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.interpolation.Interpolation
import kotlin.math.PI
import kotlin.math.cos
import kotlin.random.Random

/**
 * Smoothly wanders between random values in [0, 1]
 */
class SmoothRandom(private val random: Random, private val minSeconds: Float, private val maxSeconds: Float) {
    private var from = random.nextFloat()
    private var to = random.nextFloat()
    private var elapsed = 0f
    private var duration = nextDuration()

    fun next(seconds: Float): Float {
        elapsed += seconds
        if (elapsed >= duration) {
            elapsed = 0f
            duration = nextDuration()
            from = to
            to = random.nextFloat()
        }
        val blend = 0.5f - 0.5f * cos(PI.toFloat() * elapsed / duration)
        return Interpolation.lerp(blend, from, to)
    }

    /**
     * @return the wandering value, moved into the range between low and high
     */
    fun next(seconds: Float, low: Float, high: Float): Float {
        return Interpolation.lerp(next(seconds), low, high)
    }

    private fun nextDuration(): Float {
        return random.nextBetween(minSeconds, maxSeconds)
    }
}

/**
 * Moves part of the way to a target on each step, to avoid sudden jumps
 */
class Smoother(private val fractionPerStep: Float, private var value: Float = 0f) {

    fun next(target: Float): Float {
        value += (target - value) * fractionPerStep
        return value
    }
}

/**
 * Flutters around 0 with a standard deviation of about 1, where each value stays close to the one before
 */
class Flutter(private val noise: WhiteNoiseSource) {
    private var value = 0f

    fun next(): Float {
        val step = noise.next() + noise.next() + noise.next()
        value = MEMORY * value + FRESH * step
        return value
    }

    private companion object {
        const val MEMORY = 0.72f
        const val FRESH = 0.694f
    }
}

package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.interpolation.Interpolation
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt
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
 *
 * @param memory from 0 to 1, how much of each value carries into the next, so higher values change more slowly
 */
class Flutter(private val noise: WhiteNoiseSource, private val memory: Float = 0.72f) {
    private val fresh = sqrt(1f - memory * memory)
    private var value = 0f

    fun next(): Float {
        val step = noise.next() + noise.next() + noise.next()
        value = memory * value + fresh * step
        return value
    }
}

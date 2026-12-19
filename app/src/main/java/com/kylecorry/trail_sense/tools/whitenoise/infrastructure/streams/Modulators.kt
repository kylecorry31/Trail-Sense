package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.interpolation.Interpolation
import com.kylecorry.sol.math.random.nextFloat
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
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
        return random.nextFloat(minSeconds, maxSeconds)
    }
}

/**
 * Moves part of the way to a target on each step, to avoid sudden jumps
 */
class Smoother(private val fractionPerStep: Float, initialValue: Float = 0f) {
    var value = initialValue
        private set

    fun next(target: Float): Float {
        if (target != value) {
            val next = value + (target - value) * fractionPerStep
            // WHY: A fade can stall due to rounding or decay into expensive subnormal values near silence
            value = if (next == value || (target == 0f && abs(next) < 1e-8f)) target else next
        }
        return value
    }
}

/**
 * Wanders smoothly around 0 with a standard deviation of about 1, changing about as fast as the given hertz
 */
class Wander(private val noise: WhiteNoiseSource, private val hertz: Float) {
    private var rough = 0f
    private var smooth = 0f
    private var stepSeconds = 0f
    private var memory = 1f
    private var noiseLevel = 0f
    private var spread = 1f

    fun next(seconds: Float): Float {
        if (seconds != stepSeconds) {
            stepSeconds = seconds
            memory = exp(-2f * PI.toFloat() * hertz * seconds)
            noiseLevel = sqrt(1f - memory * memory)
            spread = sqrt(1f + memory * memory)
        }
        rough = memory * rough + noiseLevel * noise.nextUnitVariance()
        smooth += (1f - memory) * (rough - smooth)
        // WHY: Smoothing the rough line again shrinks its spread by this much
        return smooth * (1f + memory) / spread
    }
}

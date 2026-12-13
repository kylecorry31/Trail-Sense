package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.interpolation.Interpolation
import com.kylecorry.sol.math.statistics.Statistics
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * @param position from 0 (left) to 1 (right)
 */
class Pan(position: Float) {
    val left = cos(position * PI.toFloat() / 2f)
    val right = sin(position * PI.toFloat() / 2f)
}

/**
 * @return the value at a position between indexes, where the values past either end are 0
 */
fun FloatArray.interpolate(position: Float): Float {
    val below = floor(position).toInt()
    return Interpolation.lerp(position - below, getOrElse(below) { 0f }, getOrElse(below + 1) { 0f })
}

/**
 * @return a smooth rise and fall, from 1 when the offset is 0 to 0 when it is half of the width or more
 */
fun cosineBump(offset: Float, width: Float): Float {
    val position = offset / width
    return if (position > -0.5f && position < 0.5f) cos(PI.toFloat() * position) else 0f
}

fun decibelsToAmplitude(decibels: Float): Float {
    return 10f.pow(decibels / 20f)
}

fun decibelsToPower(decibels: Float): Float {
    return 10f.pow(decibels / 10f)
}

fun Random.nextBetween(from: Float, to: Float): Float {
    return Interpolation.lerp(nextFloat(), from, to)
}

/**
 * @param percentiles evenly spaced percentiles of the values to imitate, from lowest to highest
 */
fun Random.nextFromPercentiles(percentiles: List<Float>): Float {
    return Statistics.quantile(percentiles, nextFloat())
}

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

class FastNoise(seed: Int) {
    private var state = seed * 747796405 + 1

    /**
     * Uniform in [-1, 1)
     */
    fun next(): Float {
        state = state xor (state shl 13)
        state = state xor (state ushr 17)
        state = state xor (state shl 5)
        return state * (1f / Int.MAX_VALUE)
    }
}

class LowPass {
    private var value = 0f

    fun next(input: Float, coefficient: Float): Float {
        value += coefficient * (input - value)
        return value
    }

    companion object {
        fun coefficient(cutoff: Float, sampleRate: Int): Float {
            return 1f - exp(-2f * PI.toFloat() * cutoff / sampleRate)
        }
    }
}

object SineTable {
    private const val SIZE = 4096
    private val values = FloatArray(SIZE) { sin(2 * PI * it / SIZE).toFloat() }

    /**
     * @param phase in cycles, must not be negative
     */
    fun sine(phase: Float): Float {
        return values[(phase * SIZE).toInt() and (SIZE - 1)]
    }
}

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

    private fun nextDuration(): Float {
        return random.nextBetween(minSeconds, maxSeconds)
    }
}

package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.interpolation.Interpolation
import com.kylecorry.sol.math.statistics.Statistics
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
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

/**
 * Sets the total power of the amplitudes, keeping the balance between them
 */
fun FloatArray.scaleToPower(power: Float) {
    var total = 0f
    for (amplitude in this) {
        total += amplitude * amplitude
    }
    val scale = sqrt(power / total)
    for (i in indices) {
        this[i] *= scale
    }
}

fun decibelsToAmplitude(decibels: Float): Float {
    return 10f.pow(decibels / 20f)
}

fun decibelsToPower(decibels: Float): Float {
    return 10f.pow(decibels / 10f)
}

/**
 * @return true when something which happens at random, this often, happens during this time
 */
fun Random.nextEvent(timesPerSecond: Float, seconds: Float): Boolean {
    return nextFloat() < timesPerSecond * seconds
}

/**
 * @return a value from 0 to 1 which is usually close to 0
 */
fun Random.nextMostlySmall(): Float {
    val value = nextFloat()
    return value * value * value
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
 * @return the sample, with anything past the knee rounded off so that it never passes 1
 */
fun softLimit(sample: Float, knee: Float): Float {
    val level = abs(sample)
    if (level <= knee) {
        return sample
    }
    return sign(sample) * (knee + (1f - knee) * tanh((level - knee) / (1f - knee)))
}

/**
 * Mixes something both ears hear with something only one does, without changing how loud it is
 *
 * @param sharedPower from 0 (the ears have nothing in common) to 1 (they are identical)
 */
class PowerBlend(sharedPower: Float) {
    private val sharedGain = sqrt(sharedPower)
    private val ownGain = sqrt(1f - sharedPower)

    fun mix(shared: Float, own: Float): Float {
        return shared * sharedGain + own * ownGain
    }
}

/**
 * @return an amplitude gain which is up to this many decibels louder or quieter
 */
fun Random.nextGain(decibels: Float): Float {
    return decibelsToAmplitude(nextBetween(-decibels, decibels))
}

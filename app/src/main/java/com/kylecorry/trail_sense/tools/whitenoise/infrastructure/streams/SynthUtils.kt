package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.interpolation.Interpolation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * @param position from 0 (left) to 1 (right)
 */
class Pan(position: Float) {
    var left = 0f
        private set
    var right = 0f
        private set

    val leftPower: Float
        get() = left * left

    val rightPower: Float
        get() = right * right

    init {
        moveTo(position)
    }

    /**
     * @param position from 0 (left) to 1 (right)
     */
    fun moveTo(position: Float) {
        left = cos(position * PI.toFloat() / 2f)
        right = sin(position * PI.toFloat() / 2f)
    }

    /**
     * Places the sound in the direction of a point in front of the listener
     *
     * @param rightMeters how far the point is to the right, or to the left when negative
     */
    fun moveToward(rightMeters: Float, aheadMeters: Float) {
        moveTo(0.5f + atan2(rightMeters, aheadMeters) / PI.toFloat())
    }
}

/**
 * @return the value at a position between indexes, where the values past either end are 0
 */
fun FloatArray.interpolate(position: Float): Float {
    val below = floor(position).toInt()
    return Interpolation.lerp(position - below, getOrElse(below) { 0f }, getOrElse(below + 1) { 0f })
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

/**
 * @return the share of the gap to its input which a one pole low pass filter at this cutoff closes each sample
 */
fun onePoleStep(hertz: Float, sampleRate: Int): Float {
    return 1f - exp(-2f * PI.toFloat() * hertz / sampleRate)
}

fun decibelsToAmplitude(decibels: Float): Float {
    return 10f.pow(decibels / 20f)
}

fun decibelsToPower(decibels: Float): Float {
    return 10f.pow(decibels / 10f)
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

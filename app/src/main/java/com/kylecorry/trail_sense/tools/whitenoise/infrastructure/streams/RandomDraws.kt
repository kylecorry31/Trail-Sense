package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.random.nextExponential
import com.kylecorry.sol.math.random.nextFloat
import kotlin.random.Random

private const val RAREST_PER_SECOND = 0.01f

/**
 * @return true when something which happens at random, this often, happens during this time
 */
fun Random.nextEvent(timesPerSecond: Float, seconds: Float): Boolean {
    return nextFloat() < timesPerSecond * seconds
}

/**
 * @return the number of samples until something which happens at random, this often, next happens
 */
fun Random.nextWaitSamples(timesPerSecond: Float, sampleRate: Int): Int {
    return 1 + (nextExponential(1f / timesPerSecond.coerceAtLeast(RAREST_PER_SECOND)) * sampleRate).toInt()
}

/**
 * @return a random value with a bell shaped spread around 0 and a standard deviation of 1
 */
fun Random.nextNormal(): Float {
    return (nextFloat() + nextFloat() + nextFloat()) * 2f - 3f
}

/**
 * @return an amplitude gain which is up to this many decibels louder or quieter
 */
fun Random.nextGain(decibels: Float): Float {
    return decibelsToAmplitude(nextFloat(-decibels, decibels))
}

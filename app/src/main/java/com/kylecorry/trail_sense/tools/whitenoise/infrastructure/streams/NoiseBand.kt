package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Narrows white noise to a band, which is heard as pitched without the hard edge of a pure tone
 *
 * @param level the RMS of the output while the input has an amplitude of 1
 */
class NoiseBand(
    private val frequency: Float,
    private val bandwidth: Float,
    private val level: Float
) {
    private var feedback1 = 0f
    private var feedback2 = 0f
    private var gain = 0f
    private var first1 = 0f
    private var first2 = 0f
    private var second1 = 0f
    private var second2 = 0f

    fun prepare(sampleRate: Int) {
        val radius = exp(-PI.toFloat() * bandwidth / sampleRate)
        feedback1 = 2f * radius * cos(2f * PI.toFloat() * frequency / sampleRate)
        feedback2 = -radius * radius

        var energy = 0f
        var a1 = 0f
        var a2 = 0f
        var b1 = 0f
        var b2 = 0f
        for (i in 0 until sampleRate / 20) {
            val a = (if (i == 0) 1f else 0f) + feedback1 * a1 + feedback2 * a2
            a2 = a1
            a1 = a
            val b = a + feedback1 * b1 + feedback2 * b2
            b2 = b1
            b1 = b
            energy += b * b
        }
        // WHY: The noise is uniform from -1 to 1, which has a variance of one third
        gain = level / sqrt(energy / 3f)
    }

    /**
     * @param noise uniform noise from -1 to 1
     */
    fun next(noise: Float, amplitude: Float): Float {
        // WHY: Keeps the filters from decaying into denormal numbers, which are very slow to process
        val first = noise * (amplitude + FLOOR) + feedback1 * first1 + feedback2 * first2
        first2 = first1
        first1 = first
        val second = first + feedback1 * second1 + feedback2 * second2
        second2 = second1
        second1 = second
        return second * gain
    }

    companion object {
        private const val FLOOR = 1e-6f
    }
}

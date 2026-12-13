package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Softens everything above the cutoff, in hertz
 *
 * @param poles 1 or 2, where 2 cuts more steeply
 */
class LowPass(cutoff: Float, poles: Int = 1) {
    private val isSteep = poles == 2
    private var coefficient = 0f
    private var coefficientSampleRate = 0
    private var first = 0f
    private var second = 0f

    var cutoff = cutoff
        set(value) {
            field = value
            coefficientSampleRate = 0
        }

    fun next(input: Float, sampleRate: Int): Float {
        if (sampleRate != coefficientSampleRate) {
            prepare(sampleRate)
        }
        first += coefficient * (input - first)
        if (isSteep) {
            second += coefficient * (first - second)
            return second
        }
        return first
    }

    // WHY: Kept out of next, which needs to stay small enough to be inlined as it runs on every sample
    private fun prepare(sampleRate: Int) {
        coefficient = 1f - exp(-2f * PI.toFloat() * cutoff / sampleRate)
        coefficientSampleRate = sampleRate
    }
}

/**
 * Softens everything below the cutoff, in hertz
 */
class HighPass(cutoff: Float) {
    private val below = LowPass(cutoff)

    var cutoff: Float by below::cutoff

    fun next(input: Float, sampleRate: Int): Float {
        return input - below.next(input, sampleRate)
    }
}

/**
 * Keeps the frequencies between two cutoffs, in hertz
 */
class BandPass(lowCutoff: Float = 0f, highCutoff: Float = 0f, highCutoffPoles: Int = 1) {
    private val highPass = HighPass(lowCutoff)
    private val lowPass = LowPass(highCutoff, highCutoffPoles)

    var lowCutoff: Float by highPass::cutoff
    var highCutoff: Float by lowPass::cutoff

    fun next(input: Float, sampleRate: Int): Float {
        return lowPass.next(highPass.next(input, sampleRate), sampleRate)
    }
}

/**
 * Rings around a frequency, which turns noise into a whistle or a whoosh
 *
 * @param damping from 0 to 1, where less damping rings on a narrower pitch
 */
class ResonantFilter(private val damping: Float) {
    private var coefficient = 0f
    private var low = 0f
    private var band = 0f

    fun tune(frequency: Float, sampleRate: Int) {
        coefficient = 2f * sin(PI.toFloat() * frequency / sampleRate)
    }

    fun next(input: Float): Float {
        low += coefficient * band
        val high = input - low - damping * band
        band += coefficient * high
        return band * damping
    }
}

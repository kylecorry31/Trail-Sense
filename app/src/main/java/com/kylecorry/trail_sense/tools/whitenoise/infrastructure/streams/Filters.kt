package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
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
        coefficient = onePoleStep(cutoff, sampleRate)
        coefficientSampleRate = sampleRate
    }
}

/**
 * Softens everything below the cutoff, in hertz
 *
 * @param poles 1 or 2, where 2 cuts more steeply
 */
class HighPass(cutoff: Float, poles: Int = 1) {
    private val firstBelow = LowPass(cutoff)
    private val secondBelow = if (poles == 2) LowPass(cutoff) else null

    fun next(input: Float, sampleRate: Int): Float {
        val first = input - firstBelow.next(input, sampleRate)
        return if (secondBelow == null) first else first - secondBelow.next(first, sampleRate)
    }
}

/**
 * Keeps the frequencies between two cutoffs, in hertz
 */
class BandPass(private var lowCutoff: Float = 0f, private var highCutoff: Float = 0f) {
    private var tunedSampleRate = 0
    private var lowStep = 0f
    private var highStep = 0f
    private var below = 0f
    private var band = 0f

    fun tune(lowHertz: Float, highHertz: Float) {
        lowCutoff = lowHertz
        highCutoff = highHertz
        tunedSampleRate = 0
    }

    fun next(input: Float, sampleRate: Int): Float {
        if (sampleRate != tunedSampleRate) {
            lowStep = onePoleStep(lowCutoff, sampleRate)
            highStep = onePoleStep(highCutoff, sampleRate)
            tunedSampleRate = sampleRate
        }
        below += lowStep * (input - below)
        band += highStep * (input - below - band)
        return band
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

/**
 * A mode of something struck, which rings at its own pitch for about quality / pi cycles, peaking at the same level
 * whatever its quality
 */
class Resonator(private val hertz: Float, private val quality: Float) {
    private var b0 = 0f
    private var a1 = 0f
    private var a2 = 0f
    private var input1 = 0f
    private var input2 = 0f
    private var output1 = 0f
    private var output2 = 0f

    fun tune(sampleRate: Int) {
        input1 = 0f
        input2 = 0f
        output1 = 0f
        output2 = 0f
        if (hertz > sampleRate * 0.45f) {
            b0 = 0f
            a1 = 0f
            a2 = 0f
            return
        }
        val angle = 2f * PI.toFloat() * hertz / sampleRate
        val alpha = sin(angle) / (2f * quality)
        val scale = 1f / (1f + alpha)
        b0 = alpha * scale
        a1 = -2f * cos(angle) * scale
        a2 = (1f - alpha) * scale
    }

    fun next(input: Float): Float {
        // WHY: A ring which fades towards 0 reaches subnormal floats, which are many times slower to compute
        if (input == 0f && input2 == 0f && isFaded()) {
            output1 = 0f
            output2 = 0f
            input1 = 0f
            return 0f
        }
        val output = b0 * (input - input2) - a1 * output1 - a2 * output2
        input2 = input1
        input1 = input
        output2 = output1
        output1 = output
        return output
    }

    val isSilent: Boolean
        get() = input1 == 0f && input2 == 0f && output1 == 0f && output2 == 0f

    private fun isFaded(): Boolean {
        return abs(output1) < SILENT && abs(output2) < SILENT
    }

    private companion object {
        const val SILENT = 1e-9f
    }
}

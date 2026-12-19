package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

class WhiteNoiseSource(seed: Int) {
    private var state = seed * 747796405 + 1

    /**
     * Uniform in [-1, 1)
     */
    fun next(): Float {
        return nextBits() * (1f / Int.MAX_VALUE)
    }

    internal fun nextBits(): Int {
        var bits = state
        bits = bits xor (bits shl 13)
        bits = bits xor (bits ushr 17)
        bits = bits xor (bits shl 5)
        state = bits
        return bits
    }

    // WHY: Three independent uniform draws have unit variance together
    fun nextUnitVariance(): Float {
        return next() + next() + next()
    }
}

/**
 * White noise softened above a corner frequency, at an RMS level of 1 whatever the corner
 */
class LowPassNoise(seed: Int, hertz: Float) {
    private val noise = WhiteNoiseSource(seed)
    private var level = 0f
    private var step = 0f
    private var gain = 0f
    private var tunedSampleRate = 0

    var hertz = hertz
        set(value) {
            field = value
            tunedSampleRate = 0
        }

    fun next(sampleRate: Int): Float {
        if (sampleRate != tunedSampleRate) {
            tune(sampleRate)
        }
        level += step * (noise.next() - level)
        return level * gain
    }

    private fun tune(sampleRate: Int) {
        step = onePoleStep(hertz, sampleRate)
        val kept = 1f - step
        // WHY: Uniform noise has a third of the power of its peak, and a one pole filter keeps (1 - k) / (1 + k) of it
        gain = sqrt(3f * (1f + kept) / (1f - kept))
        tunedSampleRate = sampleRate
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

    /**
     * Half a sine, which rises smoothly from 0 to 1 and falls back
     *
     * @param progress from 0 (the start of the bump) to 1 (the end)
     */
    fun bump(progress: Float): Float {
        return sine(progress * 0.5f)
    }
}

class SineOscillator(private val frequency: Float) {
    // WHY: A float loses precision quickly, which would let harmonics drift apart
    private var phase = 0.0
    private var cyclesPerSample = 0.0
    private var tunedSampleRate = 0

    fun next(sampleRate: Int): Float {
        if (sampleRate != tunedSampleRate) {
            cyclesPerSample = frequency / sampleRate.toDouble()
            tunedSampleRate = sampleRate
        }
        val sample = SineTable.sine(phase.toFloat())
        phase += cyclesPerSample
        if (phase >= 1.0) {
            phase -= 1.0
        }
        return sample
    }
}

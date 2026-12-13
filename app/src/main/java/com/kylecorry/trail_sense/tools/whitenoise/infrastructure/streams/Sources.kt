package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.PI
import kotlin.math.sin

class WhiteNoiseSource(seed: Int) {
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
     * The shape of cosineBump, cheap enough to run on every sample
     *
     * @param progress from 0 (the start of the bump) to 1 (the end)
     */
    fun bump(progress: Float): Float {
        return sine(progress * 0.5f)
    }
}

class SineOscillator(private var frequency: Float = 0f) {
    // WHY: A float loses precision quickly, which would let harmonics drift apart
    private var phase = 0.0

    fun start(frequency: Float) {
        this.frequency = frequency
        phase = 0.0
    }

    fun next(sampleRate: Int): Float {
        val sample = SineTable.sine(phase.toFloat())
        phase += frequency / sampleRate.toDouble()
        if (phase >= 1.0) {
            phase -= 1.0
        }
        return sample
    }
}

package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.sqrt

class PinkNoiseAudioStream(seed: Int = 0) : SampleStream {
    private val noise = WhiteNoiseSource(seed)
    private val rows = FloatArray(ROWS)
    private var runningSum = 0.0
    private var previousWhite = 0f

    override fun next(sampleRate: Int): Float {
        // WHY: Random update intervals keep the octave spacing without periodic ripples in the spectrum
        val row = noise.nextBits().countTrailingZeroBits()
        if (row < rows.size) {
            val newValue = noise.next()
            runningSum += newValue.toDouble() - rows[row]
            rows[row] = newValue
        }

        // WHY: The randomized rows need extra power in the upper octaves to approximate 1/f
        val white = noise.next()
        val treble = CURRENT_WEIGHT * white + PREVIOUS_WEIGHT * previousWhite
        previousWhite = white
        return (runningSum.toFloat() + treble) * GAIN
    }

    private companion object {
        const val ROWS = 15
        const val CURRENT_WEIGHT = 1.28f
        const val PREVIOUS_WEIGHT = 0.36f
        const val TARGET_RMS = 0.18f

        // WHY: Each uniform sample in [-1, 1) has variance 1/3 before weighting
        const val VARIANCE =
            (ROWS + CURRENT_WEIGHT * CURRENT_WEIGHT + PREVIOUS_WEIGHT * PREVIOUS_WEIGHT) / 3f
        val GAIN = TARGET_RMS / sqrt(VARIANCE)
    }
}

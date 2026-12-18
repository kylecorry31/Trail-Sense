package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

internal class SpectralSampleStreamTest {

    @ParameterizedTest
    @CsvSource("5, 2048", "37, 2048", "500, 2048", "1023, 2048", "5, 64", "31, 64")
    fun playsATonePerFrequencyBin(bin: Int, size: Int) {
        val stream = SingleBinStream(bin, size)
        val left = FloatArray(SAMPLE_RATE * 2)
        val right = FloatArray(SAMPLE_RATE * 2)
        for (i in left.indices) {
            left[i] = stream.next(SAMPLE_RATE)
            right[i] = stream.next(SAMPLE_RATE)
        }

        val expectedCrossings = 2.0 * bin * SAMPLE_RATE / size * 2
        assertEquals(expectedCrossings, zeroCrossings(left).toDouble(), expectedCrossings * 0.05 + 10)
        assertEquals(expectedCrossings, zeroCrossings(right).toDouble(), expectedCrossings * 0.05 + 10)
    }

    private fun zeroCrossings(samples: FloatArray): Int {
        var count = 0
        for (i in 1 until samples.size) {
            if ((samples[i - 1] < 0f) != (samples[i] < 0f)) {
                count++
            }
        }
        return count
    }

    private class SingleBinStream(private val bin: Int, size: Int) : SpectralSampleStream(1, size) {
        override fun fillSpectrum(sampleRate: Int) {
            addFrequency(bin, 1f)
        }
    }

    private companion object {
        const val SAMPLE_RATE = 44100
    }
}

package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.analysis.FrequencyAnalysis
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.math.pow

internal class NoiseSpectrumTest {

    @Test
    fun `white noise power doubles each octave`() {
        assertOctavePower(WhiteNoiseAudioStream(), ratio = 2.0)
    }

    @Test
    fun `pink noise has equal power in each octave`() {
        assertOctavePower(PinkNoiseAudioStream(), ratio = 1.0)
    }

    @Test
    fun `brown noise power halves each octave above the bass corner`() {
        assertOctavePower(BrownNoiseAudioStream(), ratio = 0.5, firstBin = 32, octaves = 4)
    }

    private fun assertOctavePower(
        stream: SampleStream,
        ratio: Double,
        firstBin: Int = 8,
        octaves: Int = 8
    ) {
        val sampleRate = 44100
        val window = FrequencyAnalysis.hanningWindow(4096)
        val power = DoubleArray(octaves)
        repeat(32) {
            val samples = List(window.size) { stream.next(sampleRate) * window[it] }
            val spectrum = FrequencyAnalysis.fft(samples)
            for (octave in power.indices) {
                val start = firstBin shl octave
                for (bin in start until 2 * start) {
                    val magnitude = spectrum[bin].magnitude
                    power[octave] += magnitude * magnitude
                }
            }
        }

        val normalized = power.mapIndexed { octave, value -> value / ratio.pow(octave) }
        val average = normalized.average()
        normalized.forEachIndexed { octave, value ->
            val startHz = (firstBin shl octave) * sampleRate / window.size
            assertEquals(average, value, average * 0.2, "Octave starting at $startHz Hz")
        }
    }
}

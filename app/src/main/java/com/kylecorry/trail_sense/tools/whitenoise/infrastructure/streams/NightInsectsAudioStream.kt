package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

class NightInsectsAudioStream(private val setting: Setting, seed: Int = 0) :
    SpectralSampleStream(seed + 1) {

    enum class Setting(val frequencies: ClosedFloatingPointRange<Float>) {
        Low(1800f..3500f),
        High(3600f..6500f)
    }

    private val lowSwell = SmoothRandom(Random(seed + 2), 3f, 8f)
    private val highSwell = SmoothRandom(Random(seed + 3), 3f, 8f)
    private var amplitudes: FloatArray? = null

    override fun fillSpectrum(sampleRate: Int) {
        val spectrum = amplitudes ?: createAmplitudes(sampleRate).also { amplitudes = it }
        val seconds = HOP / sampleRate.toFloat()
        val low = 0.85f + 0.3f * lowSwell.next(seconds)
        val high = 0.85f + 0.3f * highSwell.next(seconds)
        for (bin in 1 until BINS) {
            addFrequency(bin, spectrum[bin] * (if (bin < SPLIT_BIN) low else high))
        }
    }

    private fun createAmplitudes(sampleRate: Int): FloatArray {
        val amplitudes = FloatArray(BINS)
        var total = 0f
        for (bin in 1 until BINS) {
            val frequency = bin * sampleRate / SIZE.toFloat()
            val position = (frequency / CELL_HZ - 0.5f).coerceAtLeast(0f)
            val index = position.toInt()
            if (index >= SPECTRUM.size - 1 || frequency !in setting.frequencies) {
                continue
            }
            val decibels = SPECTRUM[index] + (SPECTRUM[index + 1] - SPECTRUM[index]) * (position - index)
            val power = 10f.pow(decibels / 10f)
            amplitudes[bin] = sqrt(power)
            total += power
        }
        val scale = sqrt(POWER / total)
        for (bin in amplitudes.indices) {
            amplitudes[bin] *= scale
        }
        return amplitudes
    }

    companion object {
        private const val CELL_HZ = 100f
        private const val SPLIT_BIN = 158
        private const val POWER = 0.0024f

        // WHY: The steady background spectrum of a summer night, measured from a recording, in dB per 100 Hz
        private val SPECTRUM = floatArrayOf(
            -60f, -24f, -26f, -31f, -34f, -35f, -36f, -37f, -38f, -39f, -41f, -42f, -43f,
            -43f, -43f, -43f, -43f, -43f, -39f, -29f, -19f, -13f, -14f, -10f, -2f, 0f,
            -2f, -4f, -11f, -10f, -13f, -21f, -27f, -31f, -32f, -32f, -31f, -29f, -26f,
            -23f, -20f, -15f, -12f, -9f, -6f, -4f, -3f, -3f, -4f, -9f, -11f, -13f,
            -15f, -19f, -21f, -19f, -20f, -24f, -25f, -24f, -25f, -25f, -25f, -26f, -28f,
            -31f, -33f, -35f, -36f, -37f, -38f, -38f, -37f, -36f, -35f, -34f, -35f, -36f,
            -36f, -36f, -35f, -36f, -37f, -37f, -37f, -37f, -36f, -35f, -34f, -34f, -34f,
            -34f, -33f, -33f, -33f, -32f, -33f, -34f, -35f, -35f, -36f, -36f, -37f, -38f,
            -38f, -38f, -39f, -41f, -42f, -42f, -42f, -42f, -42f, -43f, -46f, -46f, -46f,
            -46f, -46f, -47f, -47f, -48f, -48f, -48f, -48f, -48f, -49f, -49f, -49f, -49f
        )
    }
}

package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Builds noise with a chosen spectrum out of overlapping blocks of random phases
 */
abstract class SpectralSampleStream(noiseSeed: Int) : StereoSampleStream() {

    protected val noise = FastNoise(noiseSeed)

    private val real = FloatArray(SIZE)
    private val imaginary = FloatArray(SIZE)
    private val window = FloatArray(SIZE) { sin(PI * (it + 0.5) / SIZE).toFloat() }
    private val twiddleReal = FloatArray(SIZE / 2) { cos(2 * PI * it / SIZE).toFloat() }
    private val twiddleImaginary = FloatArray(SIZE / 2) { sin(2 * PI * it / SIZE).toFloat() }
    private val leftBlock = FloatArray(HOP)
    private val rightBlock = FloatArray(HOP)
    private val leftTail = FloatArray(HOP)
    private val rightTail = FloatArray(HOP)
    private var frame = HOP

    final override fun nextFrame(sampleRate: Int) {
        if (frame == HOP) {
            synthesize(sampleRate)
            frame = 0
        }
        left = leftBlock[frame]
        right = rightBlock[frame]
        frame++
    }

    /**
     * Called once per block, to add the frequencies which make up the next block
     */
    protected abstract fun fillSpectrum(sampleRate: Int)

    /**
     * @param bin from 1 to BINS - 1, where bin k is the frequency k * sampleRate / SIZE
     */
    protected fun addFrequency(bin: Int, amplitude: Float) {
        addBin(bin, amplitude)
        addBin(SIZE - bin, amplitude)
    }

    private fun addBin(bin: Int, amplitude: Float) {
        val phase = noise.next() * 0.5f + 0.5f
        real[bin] = amplitude * SineTable.sine(phase + 0.25f)
        imaginary[bin] = amplitude * SineTable.sine(phase)
    }

    /* WHY: The random phases make the real and imaginary parts of the transform independent, so one
     * transform provides both the left and right channels */
    private fun synthesize(sampleRate: Int) {
        real.fill(0f)
        imaginary.fill(0f)
        fillSpectrum(sampleRate)
        transform()
        for (i in 0 until HOP) {
            leftBlock[i] = leftTail[i] + real[i] * window[i]
            rightBlock[i] = rightTail[i] + imaginary[i] * window[i]
            leftTail[i] = real[i + HOP] * window[i + HOP]
            rightTail[i] = imaginary[i + HOP] * window[i + HOP]
        }
    }

    private fun transform() {
        var j = 0
        for (i in 1 until SIZE) {
            var bit = SIZE shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j or bit
            if (i < j) {
                real[i] = real[j].also { real[j] = real[i] }
                imaginary[i] = imaginary[j].also { imaginary[j] = imaginary[i] }
            }
        }

        var length = 2
        while (length <= SIZE) {
            val half = length / 2
            val step = SIZE / length
            for (start in 0 until SIZE step length) {
                for (i in 0 until half) {
                    val cos = twiddleReal[i * step]
                    val sin = twiddleImaginary[i * step]
                    val a = start + i
                    val b = a + half
                    val r = real[b] * cos - imaginary[b] * sin
                    val m = real[b] * sin + imaginary[b] * cos
                    real[b] = real[a] - r
                    imaginary[b] = imaginary[a] - m
                    real[a] += r
                    imaginary[a] += m
                }
            }
            length *= 2
        }
    }

    companion object {
        const val SIZE = 2048
        const val HOP = SIZE / 2
        const val BINS = SIZE / 2
    }
}

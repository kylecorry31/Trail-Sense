package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.analysis.InPlaceFourierTransform
import com.kylecorry.sol.math.interpolation.Interpolation
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.sin

/**
 * Builds noise with a chosen spectrum out of overlapping blocks of random phases
 *
 * @param size the frames in a block, which must be a power of 2. Smaller blocks allow faster changes in
 * volume, but coarser control over frequency
 */
abstract class SpectralSampleStream(noiseSeed: Int, private val size: Int = SIZE) : StereoSampleStream() {

    protected val noise = WhiteNoiseSource(noiseSeed)

    protected val hop = size / 2

    private val fourier = InPlaceFourierTransform.of(size)
    private val risingWindow = risingWindow(size)
    private val real = FloatArray(size)
    private val imaginary = FloatArray(size)
    private val leftTail = FloatArray(hop)
    private val rightTail = FloatArray(hop)
    private var hasFrequencies = false
    private var frame = hop

    final override fun nextFrame(sampleRate: Int) {
        if (frame == hop) {
            synthesize(sampleRate)
            frame = 0
        }
        val rising = risingWindow[frame]
        left = leftTail[frame] + real[frame] * rising
        right = rightTail[frame] + imaginary[frame] * rising
        frame++
    }

    /**
     * @return the next frame of one channel, for noise which is heard from a single direction
     */
    fun nextMono(sampleRate: Int): Float {
        val sample = next(sampleRate)
        next(sampleRate)
        return sample
    }

    /**
     * Called once per block, to add the frequencies which make up the next block
     */
    protected abstract fun fillSpectrum(sampleRate: Int)

    /**
     * @param bin from 1 to size / 2 - 1, where bin k is the frequency k * sampleRate / size
     */
    protected fun addFrequency(bin: Int, amplitude: Float) {
        if (amplitude == 0f) {
            return
        }
        hasFrequencies = true
        addBin(bin, amplitude)
        addBin(size - bin, amplitude)
    }

    /**
     * Adds evenly spaced bands of noise, blending from each band into the next so there are no steps
     *
     * @param amplitudes the amplitude of each band, from the lowest frequency
     * @param lowestCenter the center of the first band, in hertz
     * @param spacing the hertz between the centers of the bands
     */
    protected fun addBands(
        sampleRate: Int,
        amplitudes: FloatArray,
        lowestCenter: Float,
        spacing: Float,
        gain: Float
    ) {
        val binWidth = sampleRate / size.toFloat()
        var bin = ceil((lowestCenter - spacing) / binWidth).toInt().coerceAtLeast(1)
        while (bin < size / 2) {
            val position = (bin * binWidth - lowestCenter) / spacing
            if (position >= amplitudes.size) {
                break
            }
            val amplitude = amplitudes.interpolate(position)
            if (amplitude > 0f) {
                addFrequency(bin, amplitude * gain)
            }
            bin++
        }
    }

    /**
     * Adds noise from bands of different widths, visiting each frequency below the limit
     *
     * @param centers the center of each band, in hertz, from lowest to highest
     * @param amplitude gets the amplitude of a frequency which is the blend of the way from band to band + 1
     */
    protected inline fun addUnevenBands(
        sampleRate: Int,
        centers: FloatArray,
        topHertz: Float,
        amplitude: (band: Int, blend: Float) -> Float
    ) {
        var band = 0
        var bin = 2
        while (bin < hop) {
            val frequency = binFrequency(bin, sampleRate)
            if (frequency >= topHertz) break
            while (band < centers.size - 2 && frequency > centers[band + 1]) {
                band++
            }
            val blend = Interpolation.norm(frequency, centers[band], centers[band + 1], true)
            addFrequency(bin, amplitude(band, blend))
            bin++
        }
    }

    protected fun binFrequency(bin: Int, sampleRate: Int): Float {
        return bin * (sampleRate / size.toFloat())
    }

    private fun addBin(bin: Int, amplitude: Float) {
        val phase = noise.next() * 0.5f + 0.5f
        // WHY: Writing directly in bit-reversed order avoids rearranging the entire block before the FFT
        val index = fourier.bitReversedIndex(bin)
        real[index] = amplitude * SineTable.sine(phase + 0.25f)
        imaginary[index] = amplitude * SineTable.sine(phase)
    }

    /* WHY: The random phases make the real and imaginary parts of the transform independent, so one
     * transform provides both the left and right channels */
    private fun synthesize(sampleRate: Int) {
        // WHY: The second half of each block fades out under the first half of the next, and the window is symmetric
        for (i in 0 until hop) {
            val falling = risingWindow[hop - 1 - i]
            leftTail[i] = real[i + hop] * falling
            rightTail[i] = imaginary[i + hop] * falling
        }
        real.fill(0f)
        imaginary.fill(0f)
        hasFrequencies = false
        fillSpectrum(sampleRate)
        if (hasFrequencies) {
            fourier.inverse(real, imaginary)
        }
    }

    companion object {
        const val SIZE = 2048
        const val HOP = SIZE / 2
        const val BINS = SIZE / 2

        private val risingWindows = HashMap<Int, FloatArray>()

        // WHY: The window is the same for every stream of a size, so it is shared
        private fun risingWindow(size: Int): FloatArray {
            return synchronized(risingWindows) {
                risingWindows.getOrPut(size) { FloatArray(size / 2) { sin(PI * (it + 0.5) / size).toFloat() } }
            }
        }
    }
}

package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.interpolation.Interpolation
import com.kylecorry.sol.math.interpolation.LookupTable
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Wind past grass, twigs, and edges, where its speed sets how loud and how high it sounds
 */
class WindAudioStream(seed: Int = 0) : StereoSampleStream() {

    private val speed = WindSpeed(Random(seed), WhiteNoiseSource(seed + 1))
    private val hiss = Hiss(speed, seed + 2)
    private val whistles = Array(WHISTLE_HERTZ.size) {
        Whistle(WHISTLE_HERTZ[it], Pan(WHISTLE_PANS[it]), seed + 3 + it)
    }
    private val clock = ControlClock()

    override fun nextFrame(sampleRate: Int) {
        clock.onStep(sampleRate) { updateWhistles(it, sampleRate) }
        left = hiss.next(sampleRate)
        right = hiss.next(sampleRate)
        for (whistle in whistles) {
            addPanned(whistle.next(), whistle.pan)
        }
        left *= GAIN
        right *= GAIN
    }

    private fun updateWhistles(seconds: Float, sampleRate: Int) {
        speed.advance(seconds)
        val singing = Interpolation.norm(speed.value, SINGS_ABOVE_SPEED, FULL_ABOVE_SPEED, true)
        val level = WHISTLE_LEVEL * singing * singing * (3f - 2f * singing) * speed.value.pow(3)
        for (whistle in whistles) {
            whistle.update(speed.value, level, seconds, sampleRate)
        }
    }

    /**
     * Noise whose total power is speed^6 times that of the usual wind
     */
    private class Hiss(private val speed: WindSpeed, seed: Int) : SpectralSampleStream(seed) {
        private var tunedSampleRate = 0
        private var highPassAmplitudes = FloatArray(0)
        private var lnCornerRatios = FloatArray(0)
        private var usualAmplitude = 0f

        override fun fillSpectrum(sampleRate: Int) {
            if (sampleRate != tunedSampleRate) {
                tune(sampleRate)
            }
            val speed = speed.value
            // WHY: The eddies shed from objects speed up with the wind, which raises the corner of the spectrum in step
            val lnSpeed = ln(speed)
            val level = speed * speed * sqrt(speed) / usualAmplitude
            for (bin in 1 until highPassAmplitudes.size) {
                addFrequency(bin, level * highPassAmplitudes[bin] * ROLL_OFF.at(lnCornerRatios[bin] - lnSpeed))
            }
        }

        private fun tune(sampleRate: Int) {
            val bins = ceil(HIGHEST_HERTZ / binFrequency(1, sampleRate)).toInt().coerceAtMost(BINS)
            highPassAmplitudes = FloatArray(bins) { bin ->
                if (bin == 0) 0f else sqrt(highPass(binFrequency(bin, sampleRate)))
            }
            lnCornerRatios = FloatArray(bins) { bin -> ln(binFrequency(bin, sampleRate) / CORNER_HERTZ) }
            var usualPower = 0f
            for (bin in 1 until bins) {
                val amplitude = highPassAmplitudes[bin] * rollOff(lnCornerRatios[bin])
                usualPower += amplitude * amplitude
            }
            usualAmplitude = sqrt(usualPower)
            tunedSampleRate = sampleRate
        }

        private fun highPass(hertz: Float): Float {
            val belowLowest = LOWEST_HERTZ / hertz
            return 1f / (1f + belowLowest.pow(4))
        }

        private companion object {
            /* WHY: Sound from air flowing past objects grows with the sixth power of its speed, and falls off above
             * the frequency of the eddies they shed, so the amplitude is speed^3 / sqrt(corner) times this */
            fun rollOff(lnAboveCorner: Float): Float {
                val aboveCorner = exp(lnAboveCorner)
                return (1f + aboveCorner * aboveCorner).pow(-ROLL_OFF_POWER / 2f)
            }

            val ROLL_OFF = LookupTable(-8f, 8f, 512, ::rollOff)
        }
    }

    /**
     * The tone of wind past a wire or stem, which only sings in a stronger wind and rises in pitch with it
     */
    private class Whistle(private val usualHertz: Float, val pan: Pan, seed: Int) {
        private val noise = WhiteNoiseSource(seed)
        private val wobble = Wander(WhiteNoiseSource(seed + WHISTLE_HERTZ.size), WOBBLE_HERTZ)
        private val filter = ResonantFilter(WHISTLE_DAMPING)
        private var gain = 0f

        fun update(speed: Float, level: Float, seconds: Float, sampleRate: Int) {
            val hertz = usualHertz * speed * (1f + WOBBLE * wobble.next(seconds))
            filter.tune(hertz, sampleRate)
            // WHY: The filter lets through a band as wide as its pitch, which makes higher tones louder
            val passed = sqrt(PI.toFloat() * hertz * WHISTLE_DAMPING / (3f * sampleRate))
            gain = level / (passed * WHISTLE_NORMALIZATION)
        }

        fun next(): Float {
            return filter.next(noise.next()) * gain
        }
    }

    private companion object {
        const val GAIN = 0.04f
        const val LOWEST_HERTZ = 120f
        const val HIGHEST_HERTZ = 12000f
        const val CORNER_HERTZ = 300f
        const val ROLL_OFF_POWER = 1.6f

        val WHISTLE_HERTZ = floatArrayOf(640f, 1020f, 1530f)
        val WHISTLE_NORMALIZATION = sqrt(WHISTLE_HERTZ.size.toFloat())
        val WHISTLE_PANS = floatArrayOf(0.3f, 0.7f, 0.45f)
        /* WHY: Each whistle is split between the ears while the hiss plays fully in both, so this is the
         * approved level of 0.18 for a single channel, times the square root of 2 */
        const val WHISTLE_LEVEL = 0.25f
        const val WHISTLE_DAMPING = 0.025f
        const val SINGS_ABOVE_SPEED = 1.02f
        const val FULL_ABOVE_SPEED = 1.2f
        const val WOBBLE = 0.012f
        const val WOBBLE_HERTZ = 0.7f
    }
}

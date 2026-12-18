package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.interpolation.Interpolation
import kotlin.math.PI
import kotlin.math.ceil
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
        clock.onStep(sampleRate) { seconds ->
            speed.advance(seconds)
            for (whistle in whistles) {
                whistle.update(speed.value, seconds, sampleRate)
            }
        }
        left = hiss.next(sampleRate)
        right = hiss.next(sampleRate)
        for (whistle in whistles) {
            addPanned(whistle.next(), whistle.pan)
        }
        left *= GAIN
        right *= GAIN
    }

    /**
     * Noise whose total power is speed^6 times that of the usual wind
     */
    private class Hiss(private val speed: WindSpeed, seed: Int) : SpectralSampleStream(seed) {
        private var usualPower = 0f
        private var usualPowerSampleRate = 0
        private val spectra = arrayOfNulls<FloatArray>(SPEED_STEPS + 1)

        override fun fillSpectrum(sampleRate: Int) {
            if (sampleRate != usualPowerSampleRate) {
                usualPower = totalPower(1f, sampleRate)
                usualPowerSampleRate = sampleRate
                spectra.fill(null)
            }
            val speed = speed.value
            if (speed < MIN_SPEED || speed > MAX_SPEED) {
                addSpectrum(sampleRate, speed)
                return
            }
            // WHY: The spectrum changes slowly, so interpolating nearby speeds avoids a power calculation per bin
            val position = (speed - MIN_SPEED) * SPEED_STEPS / (MAX_SPEED - MIN_SPEED)
            val lower = position.toInt().coerceIn(0, SPEED_STEPS - 1)
            val blend = position - lower
            val first = spectrum(lower, sampleRate)
            val second = spectrum(lower + 1, sampleRate)
            for (bin in 1 until first.size) {
                addFrequency(bin, first[bin] + (second[bin] - first[bin]) * blend)
            }
        }

        private fun spectrum(step: Int, sampleRate: Int): FloatArray {
            return spectra[step] ?: run {
                val speed = MIN_SPEED + (MAX_SPEED - MIN_SPEED) * step / SPEED_STEPS
                val bins = ceil(HIGHEST_HERTZ / binFrequency(1, sampleRate)).toInt().coerceAtMost(BINS)
                FloatArray(bins) { bin ->
                    if (bin == 0) 0f else sqrt(power(binFrequency(bin, sampleRate), speed) / usualPower)
                }.also { spectra[step] = it }
            }
        }

        private fun addSpectrum(sampleRate: Int, speed: Float) {
            var bin = 1
            while (bin < BINS && binFrequency(bin, sampleRate) < HIGHEST_HERTZ) {
                addFrequency(bin, sqrt(power(binFrequency(bin, sampleRate), speed) / usualPower))
                bin++
            }
        }

        private fun totalPower(speed: Float, sampleRate: Int): Float {
            var total = 0f
            var bin = 1
            while (bin < BINS && binFrequency(bin, sampleRate) < HIGHEST_HERTZ) {
                total += power(binFrequency(bin, sampleRate), speed)
                bin++
            }
            return total
        }

        /* WHY: Sound from air flowing past objects grows with the sixth power of its speed, and the eddies
         * shed from them speed up with the wind, which raises the pitch in step */
        private fun power(hertz: Float, speed: Float): Float {
            val corner = CORNER_HERTZ * speed
            val belowLowest = LOWEST_HERTZ / hertz
            val highPass = 1f / (1f + belowLowest.pow(4))
            val aboveCorner = hertz / corner
            return speed.pow(6) * highPass * (1f + aboveCorner * aboveCorner).pow(-ROLL_OFF) / corner
        }

        private companion object {
            const val MIN_SPEED = WindSpeed.CALMEST
            const val MAX_SPEED = 2.5f
            const val SPEED_STEPS = 64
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

        fun update(speed: Float, seconds: Float, sampleRate: Int) {
            val hertz = usualHertz * speed * (1f + WOBBLE * wobble.next(seconds))
            filter.tune(hertz, sampleRate)
            val singing = Interpolation.norm(speed, SINGS_ABOVE_SPEED, FULL_ABOVE_SPEED, true)
            // WHY: The filter lets through a band as wide as its pitch, which makes higher tones louder
            val passed = sqrt(PI.toFloat() * hertz * WHISTLE_DAMPING / (3f * sampleRate))
            gain = WHISTLE_LEVEL * singing * singing * (3f - 2f * singing) * speed.pow(3) /
                    (passed * sqrt(WHISTLE_HERTZ.size.toFloat()))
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
        const val ROLL_OFF = 1.6f

        val WHISTLE_HERTZ = floatArrayOf(640f, 1020f, 1530f)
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

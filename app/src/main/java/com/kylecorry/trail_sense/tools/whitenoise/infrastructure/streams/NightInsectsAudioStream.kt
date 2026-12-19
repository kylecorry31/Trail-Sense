package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * A distant chorus of insects calling out of step with each other, so their calls blur into steady noise
 */
class NightInsectsAudioStream(setting: Setting, seed: Int = 0) : SpectralSampleStream(seed + 1) {

    enum class Setting(internal vararg val species: Species) {
        Low(
            Species(2140f, 58f, 0.13f),
            Species(2565f, 83f, 0.71f),
            Species(2675f, 223f, 0.34f)
        ),
        High(
            Species(4900f, 543f, 0.11f),
            Species(4660f, 191f, 0.575f),
            Species(5600f, 60f, 0.045f),
            Species(6270f, 178f, 0.033f)
        )
    }

    /**
     * @param spreadHertz how far the call pitch of one insect is from the species average, as a standard
     * deviation, from differences in size and temperature
     * @param amplitude the loudness of the whole species when every insect in it is calling
     */
    internal class Species(val hertz: Float, val spreadHertz: Float, val amplitude: Float)

    private val choruses: Array<Chorus>

    init {
        val random = Random(seed + 2)
        choruses = Array(setting.species.size) { Chorus(setting.species[it], random) }
    }

    private var tunedSampleRate = 0
    private var amplitudes = FloatArray(0)
    private var firstBin = 1

    override fun fillSpectrum(sampleRate: Int) {
        var changed = sampleRate != tunedSampleRate
        if (changed) {
            tune(sampleRate)
        }
        val seconds = HOP / sampleRate.toFloat()
        for (chorus in choruses) {
            if (chorus.advance(seconds)) changed = true
        }
        if (changed) {
            mix()
        }
        for (i in amplitudes.indices) {
            addFrequency(firstBin + i, amplitudes[i])
        }
    }

    private fun mix() {
        for (i in amplitudes.indices) {
            var total = 0f
            for (chorus in choruses) {
                total += chorus.powers[i] * chorus.calling
            }
            amplitudes[i] = sqrt(total)
        }
    }

    private fun tune(sampleRate: Int) {
        // WHY: Insects call independently, so their powers add rather than their amplitudes
        var total = 0f
        for (chorus in choruses) {
            for (bin in 0 until BINS) {
                total += unscaledPower(chorus.species, bin, sampleRate)
            }
        }
        val scale = POWER / (total * Chorus.AVERAGE_CALLING)
        firstBin = (1 until BINS).first { isAudible(it, sampleRate, scale) }
        val lastBin = (BINS - 1 downTo 1).first { isAudible(it, sampleRate, scale) }
        amplitudes = FloatArray(lastBin - firstBin + 1)
        for (chorus in choruses) {
            chorus.powers = FloatArray(amplitudes.size) {
                unscaledPower(chorus.species, firstBin + it, sampleRate) * scale
            }
        }
        tunedSampleRate = sampleRate
    }

    private fun isAudible(bin: Int, sampleRate: Int, scale: Float): Boolean {
        return choruses.any { unscaledPower(it.species, bin, sampleRate) * scale > SILENT_POWER }
    }

    private fun unscaledPower(species: Species, bin: Int, sampleRate: Int): Float {
        val offset = (binFrequency(bin, sampleRate) - species.hertz) / species.spreadHertz
        return species.amplitude * species.amplitude * exp(-0.5f * offset * offset)
    }

    /**
     * The insects of one species, each of which calls for a while and then rests
     */
    private class Chorus(val species: Species, private val random: Random) {
        lateinit var powers: FloatArray
        private val isCalling = BooleanArray(INSECTS) { random.nextFloat() < AVERAGE_CALLING }

        /**
         * The share of insects calling, from 0 to 1
         */
        var calling = AVERAGE_CALLING
            private set

        /**
         * @return true if any insect started or stopped calling
         */
        fun advance(seconds: Float): Boolean {
            val stopChance = seconds / CALLING_SECONDS
            val startChance = seconds / RESTING_SECONDS
            var count = 0
            for (i in isCalling.indices) {
                val switchChance = if (isCalling[i]) stopChance else startChance
                if (random.nextFloat() < switchChance) {
                    isCalling[i] = !isCalling[i]
                }
                if (isCalling[i]) {
                    count++
                }
            }
            val previous = calling
            calling = count / INSECTS.toFloat()
            return calling != previous
        }

        companion object {
            const val INSECTS = 24
            const val CALLING_SECONDS = 12f
            const val RESTING_SECONDS = 4f
            const val AVERAGE_CALLING = CALLING_SECONDS / (CALLING_SECONDS + RESTING_SECONDS)
        }
    }

    private companion object {
        const val POWER = 0.0024f
        const val SILENT_POWER = 1e-12f
    }
}

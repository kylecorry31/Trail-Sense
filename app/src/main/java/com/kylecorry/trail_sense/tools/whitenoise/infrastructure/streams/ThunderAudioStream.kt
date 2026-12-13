package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.interpolation.Interpolation
import kotlin.math.sqrt
import kotlin.random.Random

class ThunderAudioStream(seed: Int = 0) : SpectralSampleStream(seed + 1) {

    private val random = Random(seed + 10)
    private val bandAmplitudes = FloatArray(CENTERS.size)
    private val sharedFlutter = Flutter(noise)
    private val bandFlutter = Array(CENTERS.size) { Flutter(noise) }
    private val surges = Array(SURGES) { AttackDecayEnvelope() }
    private val flutterBlend = PowerBlend(sharedPower = 0.4225f)

    private var age = 0f
    private var length = 0f
    private var blocksUntilThunder = FIRST_DELAY_BLOCKS

    override fun fillSpectrum(sampleRate: Int) {
        if (blocksUntilThunder > 0) {
            blocksUntilThunder--
            if (blocksUntilThunder == 0) {
                startThunder()
            }
        } else {
            addThunder(sampleRate)
        }
    }

    private fun startThunder() {
        age = 0f
        length = random.nextBetween(32f, 42f)
        val strength = random.nextBetween(0.75f, 1f)
        surges[0].set(0f, strength, INTRO_SECONDS, 2.5f)
        var time = INTRO_SECONDS
        for (i in 1 until SURGES) {
            time += random.nextBetween(2f, 7f)
            val surge = strength * random.nextBetween(0.35f, 0.95f)
            surges[i].set(time, surge, random.nextBetween(0.15f, 0.5f), random.nextBetween(1f, 3f))
        }
    }

    private fun swell(): Float {
        var total = 0f
        for (surge in surges) {
            total += surge.level(age)
        }
        val start = (age / INTRO_SECONDS).coerceAtMost(1f)
        val end = ((length - age) / FADE_OUT_SECONDS).coerceIn(0f, 1f)
        return (total + SUSTAIN * start * start) * end * end
    }

    private fun addThunder(sampleRate: Int) {
        age += HOP / sampleRate.toFloat()
        if (age >= length) {
            blocksUntilThunder = MINIMUM_GAP_BLOCKS + random.nextInt(EXTRA_GAP_BLOCKS)
            return
        }

        updateBandAmplitudes()
        addUnevenBands(sampleRate, CENTERS, TOP_HZ) { band, blend ->
            val level = Interpolation.lerp(blend, bandAmplitudes[band], bandAmplitudes[band + 1])
            // WHY: Each band level is its total, which is spread over more bins the wider the band is
            level * VOLUME / sqrt(Interpolation.lerp(blend, WIDTHS[band], WIDTHS[band + 1]))
        }
    }

    private fun updateBandAmplitudes() {
        val swell = swell()
        // WHY: The intro starts smooth, so that it doesn't sputter while it is still faint
        val roughness = (age / INTRO_SECONDS).coerceAtMost(1f)
        // WHY: Higher frequencies are absorbed on the way, so they die out first
        val fadeTime = (age - INTRO_SECONDS).coerceAtLeast(0f)
        val shared = sharedFlutter.next()
        for (band in CENTERS.indices) {
            val wander = flutterBlend.mix(shared, bandFlutter[band].next()) * FLUTTER[band] * roughness
            val decibels = PEAKS[band] - FADES[band] * fadeTime + wander
            bandAmplitudes[band] = swell * decibelsToAmplitude(decibels)
        }
    }

    companion object {
        private const val VOLUME = 0.048f
        private const val TOP_HZ = 2600f
        private const val SURGES = 6
        private const val INTRO_SECONDS = 2.4f
        private const val FADE_OUT_SECONDS = 12f
        private const val SUSTAIN = 0.3f
        private const val FIRST_DELAY_BLOCKS = 43
        private const val MINIMUM_GAP_BLOCKS = 650
        private const val EXTRA_GAP_BLOCKS = 860

        private val CENTERS = floatArrayOf(
            54f, 75f, 97f, 118f, 140f, 183f, 247f, 323f, 430f, 581f, 786f, 1065f, 1432f, 1927f
        )
        private val WIDTHS = floatArrayOf(
            1f, 1f, 1f, 1f, 1f, 3f, 3f, 4f, 6f, 8f, 11f, 15f, 19f, 27f
        )

        // WHY: The level, fade, and flutter of each band are typical values measured from real thunder
        private val PEAKS = floatArrayOf(
            0f, -6f, -6f, -2f, -4f, -2f, -2f, -4f, -2f, -3f, -5f, -8f, -14f, -23f
        )
        private val FADES = floatArrayOf(
            0.3f, 0.25f, 0.2f, 0.45f, 0.5f, 0.4f, 0.45f, 0.6f, 0.8f, 1.1f, 1.4f, 1.9f, 2.9f, 6.5f
        )
        private val FLUTTER = floatArrayOf(
            4.3f, 4.2f, 3.9f, 4.1f, 4.5f, 3.3f, 2.9f, 2.5f, 2.2f, 2.3f, 2.4f, 2.5f, 2.6f, 2.7f
        )
    }
}

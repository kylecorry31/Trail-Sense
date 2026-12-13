package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.interpolation.Interpolation
import kotlin.math.sqrt
import kotlin.random.Random

class ThunderAudioStream(seed: Int = 0) : SpectralSampleStream(seed + 1) {

    private val random = Random(seed + 10)
    private val bandAmplitudes = FloatArray(CENTERS.size)
    private val sharedFlutter = Flutter(noise)
    private val bandFlutter = Array(CENTERS.size) { Flutter(noise) }
    private val slowSwell = Flutter(noise, memory = SLOW_SWELL_MEMORY)
    private val surges = Array(SURGES) { AttackDecayEnvelope() }
    private val flutterBlend = PowerBlend(sharedPower = 0.4225f)

    private var age = 0f
    private var length = 0f
    private var surgeGain = 0f
    private var fadeSpeed = 0f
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
        length = random.nextBetween(40f, 48f)
        // WHY: Higher frequencies fade faster from thunder which is farther away
        fadeSpeed = random.nextBetween(0.85f, 1.25f)
        setSurges()
        // WHY: Surges which overlap add up, which would make some rolls far louder than others
        val loudest = surges.maxOf { addSurges(it.peakTime) }
        surgeGain = random.nextBetween(0.85f, 1f) * LOUDEST_SWELL / loudest
    }

    private fun setSurges() {
        // WHY: The recording has a first peal, a second wave about 10 seconds in, and then a long tail
        val secondWave = random.nextBetween(8f, 11f)
        val afterSecondWave = secondWave + random.nextBetween(1f, 3f)
        val lateSurge = afterSecondWave + random.nextBetween(3f, 6f)
        val tail = lateSurge + random.nextBetween(2f, 5f)

        surges[0].set(0f, 1f, random.nextBetween(2.2f, 3.2f), random.nextBetween(0.5f, 1.2f))
        surges[1].set(
            random.nextBetween(3.5f, 6f),
            random.nextBetween(0.2f, 0.45f),
            random.nextBetween(0.5f, 1.2f),
            random.nextBetween(0.3f, 1f)
        )
        surges[2].set(
            secondWave,
            random.nextBetween(0.5f, 0.85f),
            random.nextBetween(0.3f, 1f),
            random.nextBetween(0.5f, 1.5f)
        )
        surges[3].set(
            afterSecondWave,
            random.nextBetween(0.5f, 0.9f),
            random.nextBetween(0.5f, 1.5f),
            random.nextBetween(1.5f, 3.5f)
        )
        surges[4].set(
            lateSurge,
            random.nextBetween(0.3f, 0.6f),
            random.nextBetween(0.3f, 1f),
            random.nextBetween(1.5f, 3f)
        )
        surges[5].set(
            tail,
            random.nextBetween(0.35f, 0.65f),
            random.nextBetween(1f, 2.5f),
            random.nextBetween(10f, 20f)
        )
    }

    private fun addSurges(time: Float): Float {
        var total = 0f
        for (surge in surges) {
            total += surge.level(time)
        }
        return total
    }

    private fun swell(): Float {
        val start = (age / INTRO_SECONDS).coerceAtMost(1f)
        val end = ((length - age) / FADE_OUT_SECONDS).coerceIn(0f, 1f)
        return (addSurges(age) * surgeGain + SUSTAIN * start * start) * end * end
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
        val fadeTime = (age - INTRO_SECONDS).coerceAtLeast(0f) * fadeSpeed
        val shared = sharedFlutter.next()
        val slowWander = slowSwell.next() * SLOW_SWELL_DECIBELS * roughness
        for (band in CENTERS.indices) {
            val wander = flutterBlend.mix(shared, bandFlutter[band].next()) * FLUTTER[band] * roughness
            val decibels = PEAKS[band] - FADES[band] * fadeTime + wander + slowWander
            bandAmplitudes[band] = swell * decibelsToAmplitude(decibels)
        }
    }

    companion object {
        private const val VOLUME = 0.055f
        private const val TOP_HZ = 2600f
        private const val SURGES = 6
        private const val INTRO_SECONDS = 3.4f
        private const val FADE_OUT_SECONDS = 10f
        private const val SUSTAIN = 0.36f
        private const val LOUDEST_SWELL = 0.85f
        private const val SLOW_SWELL_DECIBELS = 1.6f
        private const val SLOW_SWELL_MEMORY = 0.962f
        private const val FIRST_DELAY_BLOCKS = 43
        private const val MINIMUM_GAP_BLOCKS = 650
        private const val EXTRA_GAP_BLOCKS = 860

        private val CENTERS = floatArrayOf(
            54f, 75f, 97f, 118f, 140f, 183f, 247f, 323f, 430f, 581f, 786f, 1065f, 1432f, 1927f
        )
        private val WIDTHS = floatArrayOf(
            1f, 1f, 1f, 1f, 1f, 3f, 3f, 4f, 6f, 8f, 11f, 15f, 19f, 27f
        )

        // WHY: The level, fade, and flutter of each band were fitted to a National Park Service recording of thunder
        private val PEAKS = floatArrayOf(
            0f, -6.1f, -3.1f, 0.1f, 1f, -1.6f, -1.1f, -1.8f, -2f, -2.9f, -3.6f, -7f, -15.1f, -26.5f
        )
        private val FADES = floatArrayOf(
            0.45f, 0.4f, 0.53f, 0.73f, 0.75f, 0.58f, 0.76f, 0.86f, 1.07f, 1.33f, 1.74f, 2.23f, 2.14f, 2.14f
        )
        private val FLUTTER = floatArrayOf(
            2f, 2.2f, 2.3f, 2.6f, 2.7f, 2.2f, 1.9f, 1.8f, 1.8f, 1.5f, 1.5f, 0.9f, 0.7f, 0.5f
        )
    }
}

package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.arithmetic.Arithmetic
import com.kylecorry.sol.math.interpolation.Interpolation
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The calls of one katydid at a time, described as the loudness of each frequency band over time
 */
class KatydidCall(private val random: Random) {

    /**
     * The amplitude of each band, from LOWEST_CENTER_HERTZ in steps of BAND_HERTZ
     */
    val amplitudes = FloatArray(BANDS)

    var pan = Pan(0.5f)
        private set

    private val pulseTimes = FloatArray(MAXIMUM_PULSES)
    private val pulseLevels = FloatArray(MAXIMUM_PULSES)
    private var pulses = 0
    private var level = 0f

    // WHY: Measured from the center of the first pulse, so it is negative while waiting for a call
    private var time = -FIRST_WAIT_SECONDS
    private var isWaiting = true

    fun advance(seconds: Float) {
        time += seconds
        if (isWaiting) {
            if (time < 0f) {
                return
            }
            startCall()
        } else if (time > pulseTimes[pulses - 1] + RELEASE_SECONDS) {
            stopCall()
            return
        }
        updateAmplitudes()
    }

    private fun stopCall() {
        isWaiting = true
        time = -random.nextFromPercentiles(SILENCES)
        amplitudes.fill(0f)
    }

    private fun startCall() {
        isWaiting = false
        pulses = pickPulseCount()
        schedulePulses()
        time = -ATTACK_LEAD_SECONDS
        level = decibelsToAmplitude(random.nextFromPercentiles(DECIBELS) - LOUDEST_DECIBELS)
        pan = Pan(random.nextBetween(0.15f, 0.85f))
    }

    private fun pickPulseCount(): Int {
        val chance = random.nextFloat()
        return MINIMUM_PULSES + PULSE_CHANCES.indexOfFirst { chance <= it }.coerceAtLeast(0)
    }

    private fun schedulePulses() {
        val period = random.nextFromPercentiles(PERIODS)
        var start = 0f
        for (i in 0 until pulses) {
            pulseTimes[i] = start
            pulseLevels[i] = random.nextFromPercentiles(getPulseLevels(i))
            val wobble = random.nextBetween(1f - PERIOD_WOBBLE, 1f + PERIOD_WOBBLE)
            start += if (i == pulses - 3) FADING_PERIOD_SECONDS else period * wobble
        }
    }

    private fun getPulseLevels(pulse: Int): List<Float> {
        return when (pulse) {
            0 -> FIRST_PULSE_LEVELS
            pulses - 2 -> FADING_PULSE_LEVELS
            pulses - 1 -> LAST_PULSE_LEVELS
            else -> MIDDLE_PULSE_LEVELS
        }
    }

    private fun updateAmplitudes() {
        val betweenPulses = getBetweenPulsePower()
        val attack = getAttackPower()
        val lowLimit = getLowLimit()
        for (band in 0 until BANDS) {
            val center = LOWEST_CENTER_HERTZ + band * BAND_HERTZ
            val power = Interpolation.lerp(FLOOR[band], getPulsePower(band, center), betweenPulses)
            amplitudes[band] = LEVEL[band] * level * sqrt(power * attack * getLowGain(center, lowLimit))
        }
    }

    private fun getAttackPower(): Float {
        val attack = Interpolation.norm(time, -ATTACK_LEAD_SECONDS, ATTACK_SECONDS - ATTACK_LEAD_SECONDS, true)
        return Arithmetic.square(attack)
    }

    private fun getPulsePower(band: Int, center: Float): Float {
        // WHY: The low frequencies of each pulse start more suddenly than the high ones
        val early = Interpolation.norm(center, EARLY_BELOW_HERTZ, EARLY_BELOW_HERTZ - EARLY_RANGE_HERTZ, true)
        val attackWidth = PULSE_WIDTH_SECONDS * (1f - early * EARLY_SHORTENING)
        var total = 0f
        for (i in 0 until pulses) {
            val offset = time - pulseTimes[i] - SHIFT[band]
            val width = if (offset < 0f) attackWidth else DECAY_WIDTH_SECONDS
            total += Arithmetic.square(pulseLevels[i]) * cosineBump(offset, width).pow(POWER[band])
        }
        return total
    }

    // WHY: The quieter sound between pulses follows the loudness of the pulses around it
    private fun getBetweenPulsePower(): Float {
        val fadeIn = Interpolation.norm(time, -CARRY_LEAD_SECONDS, CARRY_ATTACK_SECONDS - CARRY_LEAD_SECONDS, true)
        val end = pulseTimes[pulses - 1] + RELEASE_SECONDS
        val fadeOut = Interpolation.norm(time, end, end - CARRY_RELEASE_SECONDS, true)

        var i = 0
        while (i < pulses - 1 && time > pulseTimes[i + 1]) {
            i++
        }
        var power = Arithmetic.square(pulseLevels[i])
        if (i < pulses - 1 && time > pulseTimes[i]) {
            val progress = (time - pulseTimes[i]) / (pulseTimes[i + 1] - pulseTimes[i])
            power = Interpolation.lerp(progress, power, Arithmetic.square(pulseLevels[i + 1]))
        }
        return power * Arithmetic.square(fadeIn) * Arithmetic.square(fadeOut)
    }

    /**
     * @return the frequency in hertz below which the sound is currently being cut
     */
    private fun getLowLimit(): Float {
        var nearness = 0f
        for (i in 0 until pulses) {
            val offset = time - pulseTimes[i]
            val width = if (offset < 0f) LOW_ATTACK_SECONDS else LOW_DECAY_SECONDS
            nearness = maxOf(nearness, Arithmetic.square(cosineBump(offset, width)))
        }
        return Interpolation.lerp(nearness, FAR_LIMIT_HERTZ, NEAR_LIMIT_HERTZ)
    }

    // WHY: The lowest frequencies drop out between the pulses, leaving only a faint uneven grain
    private fun getLowGain(center: Float, limit: Float): Float {
        if (center >= limit) {
            return 1f
        }
        val gain = decibelsToPower((center - limit) * LOW_CUT_DECIBELS_PER_HERTZ)
        if (center <= GRAIN_ABOVE_HERTZ) {
            return gain
        }
        val spread = random.nextBetween(-GRAIN_SPREAD_DECIBELS, GRAIN_SPREAD_DECIBELS)
        return maxOf(gain, decibelsToPower(GRAIN_DECIBELS + spread))
    }

    companion object {
        const val BANDS = 20
        const val LOWEST_CENTER_HERTZ = 6250f
        const val BAND_HERTZ = 500f

        private const val FIRST_WAIT_SECONDS = 0.5f
        private const val MINIMUM_PULSES = 3
        private const val MAXIMUM_PULSES = 9
        private const val PULSE_WIDTH_SECONDS = 0.135f
        private const val DECAY_WIDTH_SECONDS = 0.097f
        private const val EARLY_BELOW_HERTZ = 8500f
        private const val EARLY_RANGE_HERTZ = 2000f
        private const val EARLY_SHORTENING = 0.55f
        private const val ATTACK_LEAD_SECONDS = 0.07f
        private const val ATTACK_SECONDS = 0.06f
        private const val CARRY_LEAD_SECONDS = 0.11f
        private const val CARRY_ATTACK_SECONDS = 0.09f
        private const val CARRY_RELEASE_SECONDS = 0.12f
        private const val RELEASE_SECONDS = 0.14f
        private const val LOW_ATTACK_SECONDS = 0.05f
        private const val LOW_DECAY_SECONDS = 0.11f
        private const val NEAR_LIMIT_HERTZ = 6700f
        private const val FAR_LIMIT_HERTZ = 8000f
        private const val LOW_CUT_DECIBELS_PER_HERTZ = 0.01f
        private const val GRAIN_ABOVE_HERTZ = 6200f
        private const val GRAIN_DECIBELS = -5f
        private const val GRAIN_SPREAD_DECIBELS = 3.5f
        private const val LOUDEST_DECIBELS = 20f

        // WHY: The pulse shapes and levels were fitted to a recording of a katydid, one value per band
        private val POWER = floatArrayOf(
            13.75f, 25f, 25f, 7.5f, 5f, 5f, 5f, 7.5f, 7.5f, 7.5f,
            10f, 13.75f, 10f, 10f, 13.75f, 13.75f, 13.75f, 13.75f, 10f, 13.75f
        )
        private val FLOOR = floatArrayOf(
            0.259f, 0.259f, 0.271f, 0.294f, 0.233f, 0.25f, 0.267f, 0.188f, 0.188f, 0.188f,
            0.188f, 0.188f, 0.182f, 0.249f, 0.158f, 0.146f, 0.134f, 0.128f, 0.128f, 0.128f
        )
        private val SHIFT = floatArrayOf(
            0.006f, 0.009f, 0.006f, 0.003f, -0.003f, -0.003f, -0.003f, -0.006f, -0.006f, -0.003f,
            0f, -0.003f, 0f, 0.003f, 0.006f, 0.006f, 0.009f, 0.009f, 0.009f, 0.009f
        )
        private val LEVEL = floatArrayOf(
            0.081f, 0.237f, 0.629f, 0.789f, 0.882f, 0.992f, 0.783f, 0.853f, 1f, 0.961f,
            0.817f, 0.687f, 0.51f, 0.474f, 0.32f, 0.307f, 0.238f, 0.179f, 0.146f, 0.064f
        )

        // WHY: The share of recorded calls with at most 3 to 9 pulses
        private val PULSE_CHANCES = floatArrayOf(0.02f, 0.02f, 0.16f, 0.33f, 0.69f, 0.96f, 1f)
        private val PERIODS = listOf(0.114f, 0.121f, 0.124f, 0.128f, 0.133f)
        private val FIRST_PULSE_LEVELS = listOf(0.52f, 0.74f, 0.88f)
        private val MIDDLE_PULSE_LEVELS = listOf(0.87f, 0.93f, 0.98f)
        /* WHY: The recorded call tapers off with an early, weaker pulse which blends into the one before it,
         * leaving a clear gap before the faint last pulse */
        private const val FADING_PERIOD_SECONDS = 0.085f
        private const val PERIOD_WOBBLE = 0.05f
        private val FADING_PULSE_LEVELS = listOf(0.4f, 0.46f, 0.55f)
        private val LAST_PULSE_LEVELS = listOf(0.22f, 0.26f, 0.32f)
        private val SILENCES = listOf(0.5f, 1f, 1.6f, 2.5f, 3.3f)
        private val DECIBELS = listOf(6f, 8.5f, 12f, 15.5f, 20f)
    }
}

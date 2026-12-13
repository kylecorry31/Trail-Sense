package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The chirps of one cricket: four pulses of a nearly pure tone, each a soft swell which ends in a sharp,
 * lower pitched strike. No two chirps are quite alike.
 */
class CricketChirp(private val random: Random) {

    private val tone = TracedTone(MAIN_SECONDS, MAIN_LEVELS, MAIN_HERTZ)
    private val overtone = TracedTone(OVERTONE_SECONDS, OVERTONE_LEVELS, OVERTONE_HERTZ)
    private val leadGains = FloatArray(PULSES)
    private val strikeGains = FloatArray(PULSES)
    private val hissGains = FloatArray(PULSES)
    private var nextChirpSeconds = 0f

    /**
     * Seconds from the strike of the current chirp's first pulse
     */
    var seconds = 0f
        private set

    /**
     * The loudness of the tone while it holds its steady, higher pitch, which is the part that lingers
     */
    val steadyLevel: Float
        get() = if (tone.hertz > STEADY_ABOVE_HERTZ) tone.level else 0f

    init {
        startChirp()
    }

    fun next(sampleRate: Int): Float {
        if (seconds >= nextChirpSeconds) {
            startChirp()
        }
        val sample = tone.next(seconds, sampleRate) + overtone.next(seconds, sampleRate)
        seconds += 1f / sampleRate
        return sample
    }

    /**
     * @return how much louder or quieter than usual the hiss is at this time in the chirp
     */
    fun getHissGain(time: Float): Float {
        val pulse = getPulse(time)
        return if (pulse < PULSES && time > STRIKE_SECONDS[pulse] - SWELL_SECONDS) hissGains[pulse] else 1f
    }

    private fun startChirp() {
        for (pulse in 0 until PULSES) {
            leadGains[pulse] = random.nextGain(if (pulse == 1) 4.3f else 2.1f)
            strikeGains[pulse] = random.nextGain(if (pulse == 0) 3.5f else 1f)
            hissGains[pulse] = random.nextGain(7f)
        }
        vary(tone)
        vary(overtone)
        seconds = -LEAD_SECONDS
        nextChirpSeconds = random.nextFromPercentiles(SPACING_SECONDS) - LEAD_SECONDS
    }

    private fun vary(traced: TracedTone) {
        for (i in traced.times.indices) {
            val time = traced.times[i]
            val pulse = getPulse(time).coerceAtMost(PULSES - 1)
            val isStrike = time > STRIKE_SECONDS[pulse] - STRIKE_LEAD_SECONDS
            traced.scale(i, if (isStrike) strikeGains[pulse] else leadGains[pulse])
        }
        traced.restart()
    }

    private fun getPulse(time: Float): Int {
        var pulse = 0
        while (pulse < PULSES && time > STRIKE_SECONDS[pulse] + RING_SECONDS) {
            pulse++
        }
        return pulse
    }

    private companion object {
        const val PULSES = 4
        const val LEAD_SECONDS = 0.045f
        const val SWELL_SECONDS = 0.032f
        const val STRIKE_LEAD_SECONDS = 0.007f
        const val RING_SECONDS = 0.018f
        const val STEADY_ABOVE_HERTZ = 3950f
        val STRIKE_SECONDS = floatArrayOf(0f, 0.0453f, 0.0939f, 0.1453f)
        val SPACING_SECONDS = listOf(0.48f, 0.493f, 0.516f, 0.535f, 0.591f)

        // WHY: The points trace the loudness and pitch of a recorded cricket's chirp
        val MAIN_SECONDS = floatArrayOf(
            -0.031f, -0.017f, -0.005f, -0.004f, -0.003f, -0.001f, 0f, 0.001f, 0.002f,
            0.003f, 0.004f, 0.005f, 0.006f, 0.008f, 0.011f, 0.0193f, 0.0223f, 0.0253f,
            0.0283f, 0.0313f, 0.0363f, 0.0393f, 0.0413f, 0.0423f, 0.0433f, 0.0453f, 0.0463f,
            0.0473f, 0.0483f, 0.0493f, 0.0533f, 0.0563f, 0.0639f, 0.0659f, 0.0689f, 0.0719f,
            0.0739f, 0.0799f, 0.0849f, 0.0869f, 0.0879f, 0.0889f, 0.0899f, 0.0909f, 0.0929f,
            0.0939f, 0.0949f, 0.0959f, 0.0969f, 0.0979f, 0.0989f, 0.1009f, 0.1029f, 0.1143f,
            0.1183f, 0.1203f, 0.1233f, 0.1273f, 0.1313f, 0.1353f, 0.1373f, 0.1383f, 0.1393f,
            0.1403f, 0.1413f, 0.1423f, 0.1433f, 0.1443f, 0.1453f, 0.1463f, 0.1473f, 0.1483f,
            0.1493f, 0.1503f, 0.1513f, 0.1523f, 0.1533f, 0.1573f
        )
        val MAIN_LEVELS = floatArrayOf(
            0f, 0.025f, 0.012f, 0.049f, 0.169f, 0.298f, 0.341f, 0.307f, 0.192f,
            0.137f, 0.13f, 0.083f, 0.096f, 0.044f, 0f, 0f, 0.068f, 0.056f,
            0.114f, 0.148f, 0.311f, 0.275f, 0.166f, 0.093f, 0.182f, 0.567f, 0.421f,
            0.177f, 0.312f, 0.325f, 0.052f, 0f, 0f, 0.096f, 0.049f, 0.132f,
            0.123f, 0.338f, 0.388f, 0.3f, 0.166f, 0.175f, 0.407f, 0.605f, 0.63f,
            0.832f, 0.705f, 0.254f, 0.345f, 0.142f, 0.068f, 0.082f, 0f, 0f,
            0.084f, 0.173f, 0.144f, 0.176f, 0.361f, 0.411f, 0.359f, 0.253f, 0.123f,
            0.283f, 0.536f, 0.66f, 0.634f, 0.752f, 1f, 0.829f, 0.286f, 0.474f,
            0.225f, 0.062f, 0.098f, 0.086f, 0f, 0f
        )
        val MAIN_HERTZ = floatArrayOf(
            4063f, 3951f, 4255f, 3850f, 3774f, 3805f, 3759f, 3763f, 3872f,
            3830f, 3927f, 3899f, 3894f, 4027f, 3985f, 4231f, 3981f, 3922f,
            4041f, 4038f, 4035f, 4035f, 4033f, 4166f, 4029f, 3845f, 3735f,
            3724f, 3845f, 3908f, 4008f, 4122f, 3976f, 3906f, 4006f, 3989f,
            4067f, 4053f, 4054f, 4028f, 4096f, 4103f, 3945f, 3895f, 3718f,
            3722f, 3733f, 3836f, 3793f, 3923f, 3869f, 3881f, 3966f, 4067f,
            4074f, 3831f, 3954f, 4059f, 4056f, 4050f, 4028f, 4055f, 4200f,
            3982f, 3923f, 3871f, 3765f, 3717f, 3741f, 3723f, 3504f, 3635f,
            3563f, 3673f, 3724f, 3795f, 3932f, 3708f
        )
        val OVERTONE_SECONDS = floatArrayOf(
            -0.007f, -0.002f, 0.001f, 0.003f, 0.005f, 0.01f, 0.0193f, 0.0233f, 0.0263f,
            0.0303f, 0.0403f, 0.0423f, 0.0443f, 0.0453f, 0.0463f, 0.0473f, 0.0483f, 0.0503f,
            0.0553f, 0.0639f, 0.0669f, 0.0699f, 0.0789f, 0.0859f, 0.0889f, 0.0909f, 0.0929f,
            0.0939f, 0.1029f, 0.1163f, 0.1223f, 0.1303f, 0.1333f, 0.1373f, 0.1393f, 0.1433f,
            0.1453f, 0.1463f, 0.1483f, 0.1543f
        )
        val OVERTONE_LEVELS = floatArrayOf(
            0f, 0.008f, 0.03f, 0.006f, 0.008f, 0f, 0f, 0.011f, 0.012f,
            0.035f, 0.019f, 0.023f, 0.007f, 0.019f, 0.031f, 0.021f, 0.015f, 0.009f,
            0f, 0f, 0.015f, 0.012f, 0.1f, 0.039f, 0.043f, 0.025f, 0.017f,
            0.028f, 0f, 0f, 0.024f, 0.098f, 0.088f, 0.035f, 0.046f, 0.016f,
            0.029f, 0.017f, 0.019f, 0f
        )
        val OVERTONE_HERTZ = floatArrayOf(
            7842f, 7731f, 7618f, 7783f, 7519f, 7798f, 8130f, 7978f, 8081f,
            8152f, 8059f, 7959f, 7780f, 7834f, 7654f, 7473f, 7717f, 7543f,
            7765f, 7953f, 7889f, 8077f, 8150f, 8093f, 8009f, 8027f, 7644f,
            7612f, 7608f, 8167f, 8228f, 8147f, 8116f, 8109f, 8010f, 7916f,
            7634f, 7461f, 7360f, 7512f
        )
    }
}

/**
 * The faint hiss just below the pitch of a chirp, between and around its pulses
 */
class ChirpHiss(private val chirp: CricketChirp, seed: Int) : SpectralSampleStream(seed, BLOCK_SIZE) {

    private val amplitudes = FloatArray(LOW_SHAPE.size + HIGH_SHAPE.size)

    override fun fillSpectrum(sampleRate: Int) {
        val time = chirp.seconds + hop / sampleRate.toFloat()
        val position = (time - START_SECONDS) / STEP_SECONDS
        val low = LOW_POWERS.interpolate(position)
        val high = HIGH_POWERS.interpolate(position)
        val gain = chirp.getHissGain(time)
        for (i in LOW_SHAPE.indices) {
            amplitudes[i] = sqrt(LOW_SHAPE[i] * low) * gain
        }
        for (i in HIGH_SHAPE.indices) {
            amplitudes[LOW_SHAPE.size + i] = sqrt(HIGH_SHAPE[i] * high) * gain
        }
        addBands(sampleRate, amplitudes, LOWEST_CENTER_HERTZ, BAND_HERTZ, GAIN)
    }

    private companion object {
        // WHY: About 6 ms, which is short enough to fit between the pulses
        const val BLOCK_SIZE = 256
        const val GAIN = 0.064f
        const val LOWEST_CENTER_HERTZ = 3273f
        const val BAND_HERTZ = 172f
        const val START_SECONDS = -0.0447f
        const val STEP_SECONDS = 0.005f
        val LOW_SHAPE = floatArrayOf(0.14f, 0.33f, 0.27f, 0.27f)
        val HIGH_SHAPE = floatArrayOf(0.33f, 0.59f, 0.08f)

        // WHY: Measured every 5 ms from what the recording has besides the tone
        val LOW_POWERS = toPowers(
            -40, -40, -28, -19, -25, -19, -21, -25, -4, -14, -22, -17, -18, -16, -16,
            -19, -20, -9, -2, -21, -19, -19, -15, -13, -20, -29, -27, -8, -5, -6,
            -9, -13, -17, -5, -7, -18, -24, -10, -18, -3, -7, -5, -12, -15, -19,
            -17, -23, -16, -23, -24, -33, -28, -29, -27, -28, -31, -27, -35, -30, -33
        )
        val HIGH_POWERS = toPowers(
            -40, -35, -30, -34, -32, -40, -40, -26, -13, -20, -28, -25, -20, -18, -12,
            -19, -40, -40, -5, -6, -30, -11, -13, -10, -40, -40, -40, -7, -1, -9,
            -24, -15, -31, -7, -7, -40, -40, -17, -3, -3, -20, -13, -10, -7, -19,
            -37, -40, -14, -24, -28, -40, -35, -36, -24, -40, -39, -40, -40, -40, -40
        )
    }
}

private fun toPowers(vararg decibels: Int): FloatArray {
    return FloatArray(decibels.size) { decibelsToPower(decibels[it].toFloat()) }
}

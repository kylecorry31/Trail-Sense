package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.random.nextExponential
import com.kylecorry.sol.math.random.nextFloat
import com.kylecorry.sol.science.acoustics.Acoustics
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * The calls of one katydid at a time. Each pulse is one closing of the wings, where the scraper on one wing
 * strikes the teeth of the file on the other, and every strike sets the wings ringing.
 */
class KatydidCall(private val random: Random) {

    val pan = Pan(0.5f)

    private val modes = Array(MODE_HERTZ.size) { Resonator(MODE_HERTZ[it], MODE_QUALITY[it]) }
    // WHY: The wing pushes air forward and pulls it behind, so like any dipole small enough it sounds weaker by f^2
    private val dipoleFalloff = HighPass(Acoustics.getRadiationCutoffFrequency(WING_METERS), poles = 2)
    private val air = LowPass(20000f)
    private val clock = ControlClock()
    private var tunedSampleRate = 0
    private var speed = 0f
    private var sampleSeconds = 0f
    private var isRinging = false

    private var pulses = 0
    private var periodSeconds = 0f
    private var level = 0f
    private var time = -FIRST_WAIT_SECONDS
    private var isCalling = false
    private var teethPassed = 0f
    private var nextTooth = 0f

    fun next(sampleRate: Int): Float {
        if (sampleRate != tunedSampleRate) {
            modes.forEach { it.tune(sampleRate) }
            tunedSampleRate = sampleRate
            sampleSeconds = 1f / sampleRate
        }
        time += sampleSeconds
        if (!isCalling) {
            if (time >= 0f) startCall()
        } else if (time > pulses * periodSeconds) {
            stopCall()
        }

        clock.onStep(sampleRate) {
            speed = if (isCalling) wingSpeed() else 0f
        }

        val strike = nextStrike()
        if (strike == 0f && !isRinging) return 0f

        var ringing = 0f
        for (i in modes.indices) {
            ringing += modes[i].next(strike) * MODE_STRENGTH[i]
        }
        // WHY: The filters' tails fade into subnormal floats, which are many times slower to compute
        if (ringing == 0f) {
            isRinging = modes.any { !it.isSilent }
            return 0f
        }
        isRinging = true
        return air.next(dipoleFalloff.next(ringing, sampleRate), sampleRate)
    }

    private fun nextStrike(): Float {
        if (speed <= 0f) return 0f
        teethPassed += speed * sampleSeconds
        if (teethPassed < nextTooth) return 0f

        // WHY: The teeth are not evenly spaced, so the strikes are irregular and the call is a rasp, not a buzz
        nextTooth = teethPassed + random.nextFloat(1f - TOOTH_IRREGULARITY, 1f + TOOTH_IRREGULARITY)
        return speed / PEAK_TEETH_PER_SECOND * level
    }

    /**
     * @return how fast the scraper moves along the file, in teeth per second
     */
    private fun wingSpeed(): Float {
        val progress = time / periodSeconds
        val pulse = progress.toInt()
        val phase = progress - pulse
        val strength = pulseStrength(pulse)
        return if (phase < CLOSING_SHARE) {
            PEAK_TEETH_PER_SECOND * strength * SineTable.sine(0.5f * phase / CLOSING_SHARE)
        } else {
            // WHY: Opening the wings drags the scraper back over the teeth more lightly
            val opening = (phase - CLOSING_SHARE) / (1f - CLOSING_SHARE)
            PEAK_TEETH_PER_SECOND * strength * OPENING_STRENGTH * SineTable.bump(opening)
        }
    }

    // WHY: The wing muscles take a stroke to reach full strength, and tire over the last strokes of a call
    private fun pulseStrength(pulse: Int): Float {
        val warming = 1f - FIRST_PULSE_WEAKNESS * exp(-pulse.toFloat())
        val left = pulses - 1 - pulse
        val tiring = 1f - TIRING * exp(-left.toFloat())
        return warming * tiring
    }

    private fun stopCall() {
        isCalling = false
        time = -random.nextExponential(AVERAGE_SILENCE_SECONDS)
    }

    private fun startCall() {
        isCalling = true
        time = 0f
        teethPassed = 0f
        nextTooth = 1f
        pulses = (USUAL_PULSES + PULSE_SPREAD * random.nextNormal()).roundToInt().coerceIn(MINIMUM_PULSES, MAXIMUM_PULSES)
        periodSeconds = PERIOD_SECONDS * random.nextFloat(1f - PERIOD_SPREAD, 1f + PERIOD_SPREAD)
        // WHY: Each call comes from a different katydid in the trees, and nearer ones are louder
        val meters = random.nextFloat(NEAREST_METERS, FARTHEST_METERS)
        level = Acoustics.getSphericalSpreading(meters, NEAREST_METERS)
        // WHY: The katydids call from the treetops, so their calls pass through leaves as well as air
        air.cutoff = Acoustics.getHalfPowerFrequency(meters, celsius = 20f, humidityPercent = 80f, throughFoliage = true)
        pan.moveTo(random.nextFloat(0.15f, 0.85f))
    }

    private companion object {
        const val FIRST_WAIT_SECONDS = 0.5f
        const val USUAL_PULSES = 6.8f
        const val PULSE_SPREAD = 1.2f
        const val MINIMUM_PULSES = 3
        const val MAXIMUM_PULSES = 9
        const val PERIOD_SECONDS = 0.124f
        const val PERIOD_SPREAD = 0.05f
        const val AVERAGE_SILENCE_SECONDS = 1.6f
        const val NEAREST_METERS = 15f
        const val FARTHEST_METERS = 40f

        // WHY: The wings close for most of each pulse and open quickly to get ready for the next
        const val CLOSING_SHARE = 0.7f
        const val OPENING_STRENGTH = 0.25f
        const val FIRST_PULSE_WEAKNESS = 0.3f
        const val TIRING = 0.6f

        // WHY: About 60 teeth pass in each closing stroke
        const val PEAK_TEETH_PER_SECOND = 60f * PI.toFloat() / 2f / (CLOSING_SHARE * PERIOD_SECONDS)
        const val TOOTH_IRREGULARITY = 0.35f

        const val WING_METERS = 0.0105f

        // WHY: Measured from a katydid with 7 mm wings, and a wing's modes ring lower in proportion to its size
        val MODE_HERTZ = floatArrayOf(7650f, 10700f, 14800f).apply {
            for (i in indices) this[i] = this[i] * 0.007f / WING_METERS
        }
        val MODE_QUALITY = floatArrayOf(2.74f, 7.2f, 6.9f)
        val MODE_STRENGTH = floatArrayOf(0.88f, 0.57f, 0.19f)
    }
}

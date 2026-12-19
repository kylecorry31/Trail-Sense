package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow

/**
 * A box fan, where the blades chop the air into a hum and stir up turbulence which rushes
 */
class FanNoiseAudioStream(seed: Int = 0) : SampleStream {
    private val turbulence = LowPassNoise(seed, TURBULENCE_HERTZ)
    private val slip = Wander(WhiteNoiseSource(seed + 1), SLIP_HERTZ)
    private val clock = ControlClock()
    private var shaftTurns = 0.0
    private var turnsPerSample = 0.0
    private var strength = 0f

    override fun next(sampleRate: Int): Float {
        clock.onStep(sampleRate) { seconds -> spin(seconds, sampleRate) }
        val bladePhase = (shaftTurns * BLADES).toFloat()
        shaftTurns += turnsPerSample
        if (shaftTurns >= 1.0) shaftTurns -= 1.0

        val loading = HARMONICS[0] * SineTable.sine(bladePhase + 0.25f) +
                HARMONICS[1] * SineTable.sine(2f * bladePhase + 0.25f) +
                HARMONICS[2] * SineTable.sine(3f * bladePhase + 0.25f)
        // WHY: Each blade passing the motor struts gets a kick of extra turbulence
        val rush = turbulence.next(sampleRate) * RUSH * (1f + STRUT_RUSH * loading)
        return (rush + loading * HUM) * strength
    }

    private fun spin(seconds: Float, sampleRate: Int) {
        val tipSpeed = 1f + SLIP * slip.next(seconds)
        turnsPerSample = TURNS_PER_SECOND * tipSpeed / sampleRate
        turbulence.hertz = TURBULENCE_HERTZ * tipSpeed
        // WHY: Air pushed by a blade makes sound with a power of about its speed^6
        strength = tipSpeed * tipSpeed * tipSpeed
    }

    private companion object {
        const val TURNS_PER_SECOND = 1500.0 / 60.0
        const val BLADES = 4
        const val SLIP = 0.004f
        const val SLIP_HERTZ = 0.3f
        const val RUSH = 0.0846f
        const val HUM = 0.0857f
        const val STRUT_RUSH = 0.06f

        /* WHY: The air chopped by a blade is about as large as the blade is wide, which at the tip speed of
         * about 30 m/s gives turbulence which rushes mostly below this frequency */
        const val TURBULENCE_HERTZ = 139f

        /* WHY: Each blade pushes the air in a short smooth pulse lasting about a tenth of the gap between blades,
         * and the strength of each harmonic of a repeated bell-shaped pulse falls off as exp(-(2 pi n w)^2 / 2) */
        private const val PULSE_WIDTH = 0.108f
        val HARMONICS = FloatArray(3) {
            val n = it + 1
            exp(-0.5f * (2f * PI.toFloat() * n * PULSE_WIDTH).pow(2)) /
                    exp(-0.5f * (2f * PI.toFloat() * PULSE_WIDTH).pow(2))
        }
    }
}

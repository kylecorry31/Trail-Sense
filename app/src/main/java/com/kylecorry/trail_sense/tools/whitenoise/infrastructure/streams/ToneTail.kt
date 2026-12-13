package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.sqrt
import kotlin.random.Random

/**
 * A tone which carries on after the sound feeding it has stopped, fading away unevenly
 */
class ToneTail(
    random: Random,
    hertz: Float,
    private val fadeDecibelsPerSecond: Float,
    private val feedPerSecond: Float,
    private val flutterDecibels: Float,
    flutterSeconds: Float
) {
    private val oscillator = SineOscillator(hertz)
    private val flutter = SmoothRandom(random, flutterSeconds, flutterSeconds)
    private val clock = ControlClock()
    private var power = 0f
    private var kept = 0f
    private var gain = 0f

    /**
     * @param input the loudness of the sound which is feeding the tail
     */
    fun next(input: Float, sampleRate: Int): Float {
        clock.onStep(sampleRate) { seconds ->
            gain = decibelsToAmplitude(flutter.next(seconds, -flutterDecibels, flutterDecibels))
            kept = decibelsToPower(-fadeDecibelsPerSecond / sampleRate)
        }
        power = power * kept + input * input * (feedPerSecond / sampleRate)
        return sqrt(power) * gain * oscillator.next(sampleRate)
    }
}

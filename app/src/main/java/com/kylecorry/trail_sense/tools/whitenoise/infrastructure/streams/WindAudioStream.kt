package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class WindAudioStream(seed: Int = 0) : StereoSampleStream() {

    private val gust = SmoothRandom(Random(seed), 2f, 5f)
    private val leftSide = Side(seed + 2)
    private val rightSide = Side(seed + 3)
    private val clock = ControlClock()

    override fun nextFrame(sampleRate: Int) {
        val seconds = clock.tick(sampleRate)
        if (seconds > 0f) {
            val strength = gust.next(seconds)
            leftSide.update(strength, seconds, sampleRate)
            rightSide.update(strength, seconds, sampleRate)
        }
        left = leftSide.next()
        right = rightSide.next()
    }

    private class Side(seed: Int) {
        private val noise = FastNoise(seed)
        private val own = SmoothRandom(Random(seed), 1f, 3f)
        private val whoosh = Resonance()
        private val whistle = Resonance()
        private val body1 = LowPass()
        private val body2 = LowPass()
        private var bodyCoefficient = 0f
        private var whooshGain = 0f
        private var whistleGain = 0f
        private var bodyGain = 0f

        fun update(shared: Float, seconds: Float, sampleRate: Int) {
            val strength = 0.7f * shared + 0.3f * own.next(seconds)
            val squared = strength * strength
            whoosh.tune(220f + 650f * squared, sampleRate)
            whistle.tune(600f + 900f * squared, sampleRate)
            whooshGain = (0.08f + squared) * WHOOSH
            whistleGain = squared * squared * WHISTLE
            bodyGain = (0.3f + 0.7f * strength) * BODY
            bodyCoefficient = LowPass.coefficient(180f, sampleRate)
        }

        fun next(): Float {
            val white = noise.next()
            val body = body2.next(body1.next(white, bodyCoefficient), bodyCoefficient)
            return whoosh.next(white, WHOOSH_DAMPING) * whooshGain +
                    whistle.next(white, WHISTLE_DAMPING) * whistleGain -
                    body * bodyGain
        }
    }

    private class Resonance {
        private var coefficient = 0f
        private var low = 0f
        private var band = 0f

        fun tune(frequency: Float, sampleRate: Int) {
            coefficient = 2f * sin(PI.toFloat() * frequency / sampleRate)
        }

        fun next(input: Float, damping: Float): Float {
            low += coefficient * band
            val high = input - low - damping * band
            band += coefficient * high
            return band * damping
        }
    }

    companion object {
        private const val WHOOSH = 1f
        private const val WHISTLE = 0.32f
        private const val BODY = 1f
        private const val WHOOSH_DAMPING = 0.6f
        private const val WHISTLE_DAMPING = 0.18f
    }
}

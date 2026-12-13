package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.random.Random

class WindAudioStream(seed: Int = 0) : StereoSampleStream() {

    private val gust = SmoothRandom(Random(seed), 2f, 5f)
    private val leftSide = Side(seed + 2)
    private val rightSide = Side(seed + 3)
    private val clock = ControlClock()

    override fun nextFrame(sampleRate: Int) {
        clock.onStep(sampleRate) { seconds ->
            val strength = gust.next(seconds)
            leftSide.update(strength, seconds, sampleRate)
            rightSide.update(strength, seconds, sampleRate)
        }
        left = leftSide.next(sampleRate)
        right = rightSide.next(sampleRate)
    }

    private class Side(seed: Int) {
        private val noise = WhiteNoiseSource(seed)
        private val own = SmoothRandom(Random(seed), 1f, 3f)
        private val whoosh = ResonantFilter(damping = 0.6f)
        private val whistle = ResonantFilter(damping = 0.18f)
        private val body = LowPass(180f, poles = 2)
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
        }

        fun next(sampleRate: Int): Float {
            val white = noise.next()
            return whoosh.next(white) * whooshGain +
                    whistle.next(white) * whistleGain -
                    body.next(white, sampleRate) * bodyGain
        }
    }

    companion object {
        private const val WHOOSH = 1f
        private const val WHISTLE = 0.32f
        private const val BODY = 1f
    }
}

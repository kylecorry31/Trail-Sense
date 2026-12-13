package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.random.Random

class RainAudioStream(seed: Int = 0) : StereoSampleStream() {

    private val random = Random(seed)
    private val leftSheet = Sheet(seed + 1)
    private val rightSheet = Sheet(seed + 2)
    private val intensity = SmoothRandom(random, 6f, 15f)
    private val drops = VoicePool(Array(MAX_DROPS) { Drop() })
    private val clock = ControlClock()

    private var sheetGain = 0f

    override fun nextFrame(sampleRate: Int) {
        clock.onStep(sampleRate) { update(it, sampleRate) }

        silence()
        drops.forEachActive { addPanned(it.next(sampleRate), it.pan) }
        left = (leftSheet.next(sampleRate) * sheetGain + left) * VOLUME
        right = (rightSheet.next(sampleRate) * sheetGain + right) * VOLUME
    }

    private fun update(seconds: Float, sampleRate: Int) {
        sheetGain = intensity.next(seconds, 0.85f, 1.15f)
        if (random.nextEvent(DROPS_PER_SECOND, seconds)) {
            drops.startIdle { it.start(random, sampleRate) }
        }
    }

    /**
     * The steady wash of rain, too dense to hear single drops
     */
    private class Sheet(seed: Int) {
        private val noise = WhiteNoiseSource(seed)
        private val body = LowPass(500f, poles = 2)
        private val patter = BandPass(900f, 3500f, highCutoffPoles = 2)

        fun next(sampleRate: Int): Float {
            val white = noise.next()
            return body.next(white, sampleRate) * 0.9f + patter.next(white, sampleRate) * 0.3f
        }
    }

    private class Drop : Voice() {
        var pan = Pan(0.5f)
            private set
        private val tone = SineOscillator()
        private val attack = AttackRamp()
        private val fade = DecayEnvelope()

        fun start(random: Random, sampleRate: Int) {
            isActive = true
            tone.start(random.nextBetween(600f, 2000f))
            attack.start(ATTACK_SECONDS, sampleRate)
            val amplitude = 0.015f + 0.05f * random.nextFloat() * random.nextFloat()
            fade.start(amplitude, random.nextBetween(0.004f, 0.012f), sampleRate)
            pan = Pan(random.nextFloat())
        }

        fun next(sampleRate: Int): Float {
            val sample = tone.next(sampleRate) * fade.next() * attack.next()
            if (fade.level < 0.0005f) {
                isActive = false
            }
            return sample
        }

        companion object {
            private const val ATTACK_SECONDS = 0.001134f
        }
    }

    companion object {
        private const val MAX_DROPS = 12
        private const val DROPS_PER_SECOND = 25f
        private const val VOLUME = 0.8f
    }
}

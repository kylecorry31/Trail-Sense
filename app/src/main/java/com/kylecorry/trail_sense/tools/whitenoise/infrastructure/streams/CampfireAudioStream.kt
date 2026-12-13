package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.interpolation.Interpolation
import kotlin.random.Random

class CampfireAudioStream(seed: Int = 0) : StereoSampleStream() {

    private val random = Random(seed)
    private val activity = SmoothRandom(random, 4f, 12f)
    private val crackleNoise = WhiteNoiseSource(seed + 3)
    private val crackles = VoicePool(Array(MAX_CRACKLES) { Crackle() })
    private val leftFizz = Fizz(seed + 1)
    private val rightFizz = Fizz(seed + 2)
    private val clock = ControlClock()

    private val nextAftershock = Countdown()
    private var aftershocksLeft = 0
    private var aftershockDecibels = 0f

    override fun nextFrame(sampleRate: Int) {
        clock.onStep(sampleRate) { update(it, sampleRate) }

        silence()
        crackles.forEachActive { addPanned(it.next(crackleNoise.next(), sampleRate), it.pan) }
        left = (left * CRACKLE + leftFizz.next(sampleRate)) * VOLUME
        right = (right * CRACKLE + rightFizz.next(sampleRate)) * VOLUME
    }

    private fun update(seconds: Float, sampleRate: Int) {
        val busy = activity.next(seconds)
        val ticksPerSecond = TICKS_PER_SECOND * (0.6f + 0.8f * busy)
        leftFizz.ticksPerSecond = ticksPerSecond
        rightFizz.ticksPerSecond = ticksPerSecond

        nextAftershock.advance(seconds)
        if (random.nextEvent(2.5f + 4.5f * busy, seconds)) {
            startCrackle(sampleRate)
        }
        // WHY: A splitting log snaps and then settles with a few smaller ticks
        if (aftershocksLeft > 0 && nextAftershock.isDone) {
            startAftershock(sampleRate)
        }
    }

    private fun startCrackle(sampleRate: Int) {
        // WHY: Most crackles are faint, with only an occasional full snap
        val size = random.nextMostlySmall()
        val bang = if (random.nextFloat() < BANG_CHANCE) BANG_DECIBELS else 0f
        val decibels = Interpolation.lerp(size, -30f, 0f) + bang
        start(sampleRate, decibels, 0.0012f + 0.0022f * size)
        if (random.nextFloat() < size) {
            aftershocksLeft = 1 + random.nextInt(3)
            aftershockDecibels = decibels
            nextAftershock.restart(0.02f)
        }
    }

    private fun startAftershock(sampleRate: Int) {
        aftershocksLeft--
        start(sampleRate, aftershockDecibels - random.nextBetween(8f, 20f), 0.001f)
        nextAftershock.restart(random.nextBetween(0.01f, 0.08f))
    }

    private fun start(sampleRate: Int, decibels: Float, ringSeconds: Float) {
        crackles.startIdle { it.start(random, sampleRate, decibelsToAmplitude(decibels), ringSeconds) }
    }

    /* WHY: A fire crackles almost without pause. These ticks are too small and too many to be heard one
     * at a time, unlike a steady noise they keep the grain of a fire */
    private class Fizz(seed: Int) {
        var ticksPerSecond = 0f
        private var secondsPerFrame = 0f
        private var sampleRateOfFrame = 0
        private val random = Random(seed + 7)
        private val noise = WhiteNoiseSource(seed + 7)
        private val filter = BandPass(700f, 10000f)
        private val tick = DecayEnvelope()

        fun next(sampleRate: Int): Float {
            if (sampleRate != sampleRateOfFrame) {
                sampleRateOfFrame = sampleRate
                secondsPerFrame = 1f / sampleRate
            }
            if (random.nextEvent(ticksPerSecond, secondsPerFrame)) {
                val level = Interpolation.lerp(random.nextMostlySmall(), SMALLEST, LARGEST)
                tick.start(level, TICK_SECONDS, sampleRate)
            }
            return filter.next(noise.next() * tick.next(), sampleRate)
        }

        companion object {
            private const val SMALLEST = 0.0005f
            private const val LARGEST = 0.0027f
            private const val TICK_SECONDS = 0.002f
        }
    }

    private class Crackle : Voice() {
        var pan = Pan(0.5f)
            private set
        private val filter = BandPass()
        private val snap = DecayEnvelope()
        private val tail = DecayEnvelope()
        private var framesLeft = 0

        fun start(random: Random, sampleRate: Int, level: Float, ringSeconds: Float) {
            isActive = true
            /* WHY: A real pop is one very short spike followed by a faint tail. A longer burst sounds like
             * a key being pressed */
            snap.start(level * SNAP, SNAP_SECONDS, sampleRate)
            tail.start(level * TAIL, ringSeconds * 1.3f, sampleRate)
            filter.highCutoff = random.nextBetween(11000f, 20000f)
            filter.lowCutoff = random.nextBetween(300f, 1400f)
            framesLeft = (sampleRate * ringSeconds * 9f).toInt()
            pan = Pan(random.nextBetween(0.3f, 0.7f))
        }

        fun next(white: Float, sampleRate: Int): Float {
            // WHY: A real crack's tail is ragged, made of many tiny fractures rather than a smooth fade
            val ragged = white * white * white * 3f
            val excitation = white * snap.next() + ragged * tail.next()
            framesLeft--
            if (framesLeft <= 0) {
                isActive = false
            }
            return filter.next(excitation, sampleRate)
        }

        companion object {
            private const val SNAP = 4.5f
            private const val SNAP_SECONDS = 0.00012f
            private const val TAIL = 0.34f
        }
    }

    companion object {
        private const val MAX_CRACKLES = 10
        private const val CRACKLE = 0.24f
        private const val TICKS_PER_SECOND = 160f
        private const val BANG_CHANCE = 0.04f
        private const val BANG_DECIBELS = 5f
        private const val VOLUME = 0.9f
    }
}

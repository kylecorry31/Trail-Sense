package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.interpolation.Interpolation
import kotlin.math.exp
import kotlin.math.pow
import kotlin.random.Random

class CampfireAudioStream(seed: Int = 0) : StereoSampleStream() {

    private val random = Random(seed)
    private val activity = SmoothRandom(random, 4f, 12f)
    private val crackleNoise = FastNoise(seed + 3)
    private val crackles = Array(MAX_CRACKLES) { Crackle() }
    private val leftFizz = Fizz(seed + 1)
    private val rightFizz = Fizz(seed + 2)
    private val clock = ControlClock()

    private var secondsUntilTick = 0f
    private var ticksLeftInCluster = 0
    private var clusterLevel = 0f

    override fun nextFrame(sampleRate: Int) {
        val seconds = clock.tick(sampleRate)
        if (seconds > 0f) {
            update(seconds, sampleRate)
        }

        var leftCrackles = 0f
        var rightCrackles = 0f
        for (crackle in crackles) {
            if (crackle.isActive) {
                val sample = crackle.next(crackleNoise.next())
                leftCrackles += sample * crackle.pan.left
                rightCrackles += sample * crackle.pan.right
            }
        }
        left = (leftCrackles * CRACKLE + leftFizz.next()) * VOLUME
        right = (rightCrackles * CRACKLE + rightFizz.next()) * VOLUME
    }

    private fun update(seconds: Float, sampleRate: Int) {
        val busy = activity.next(seconds)
        val ticksPerSecond = TICKS_PER_SECOND * (0.6f + 0.8f * busy)
        leftFizz.update(ticksPerSecond, sampleRate)
        rightFizz.update(ticksPerSecond, sampleRate)

        val rate = 2.5f + 4.5f * busy

        secondsUntilTick -= seconds
        if (random.nextFloat() < rate * seconds) {
            // WHY: Cubing makes most crackles faint with only an occasional full snap
            val size = random.nextFloat().pow(3)
            val bang = if (random.nextFloat() < BANG_CHANCE) BANG_DECIBELS else 0f
            val level = Interpolation.lerp(size, -30f, 0f) + bang
            start(sampleRate, level, 0.0012f + 0.0022f * size)
            if (random.nextFloat() < size) {
                ticksLeftInCluster = 1 + random.nextInt(3)
                clusterLevel = level
                secondsUntilTick = 0.02f
            }
        }
        // WHY: A splitting log snaps and then settles with a few smaller ticks
        if (ticksLeftInCluster > 0 && secondsUntilTick <= 0f) {
            ticksLeftInCluster--
            start(sampleRate, clusterLevel - random.nextBetween(8f, 20f), 0.001f)
            secondsUntilTick = random.nextBetween(0.01f, 0.08f)
        }
    }

    private fun start(sampleRate: Int, decibels: Float, ringSeconds: Float) {
        crackles.firstOrNull { !it.isActive }
            ?.start(random, sampleRate, decibelsToAmplitude(decibels), ringSeconds)
    }

    /* WHY: A fire crackles almost without pause. These ticks are too small and too many to be heard one
     * at a time, unlike a steady noise they keep the grain of a fire */
    private class Fizz(seed: Int) {
        private val random = Random(seed + 7)
        private val noise = FastNoise(seed + 7)
        private val top = LowPass()
        private val bottom = LowPass()
        private var chance = 0f
        private var level = 0f
        private var decay = 0f
        private var topCoefficient = 0f
        private var bottomCoefficient = 0f

        fun update(ticksPerSecond: Float, sampleRate: Int) {
            chance = ticksPerSecond / sampleRate
            topCoefficient = LowPass.coefficient(10000f, sampleRate)
            bottomCoefficient = LowPass.coefficient(700f, sampleRate)
            decay = exp(-1f / (sampleRate * TICK_SECONDS))
        }

        fun next(): Float {
            if (random.nextFloat() < chance) {
                val size = random.nextFloat()
                level = SMALLEST + (LARGEST - SMALLEST) * size * size * size
            }
            val tick = noise.next() * level
            level *= decay
            return top.next(tick - bottom.next(tick, bottomCoefficient), topCoefficient)
        }

        companion object {
            private const val SMALLEST = 0.0005f
            private const val LARGEST = 0.0027f
            private const val TICK_SECONDS = 0.002f
        }
    }

    private class Crackle {
        var isActive = false
            private set
        var pan = Pan(0.5f)
            private set
        private val top = LowPass()
        private val bottom = LowPass()
        private var snap = 0f
        private var snapDecay = 0f
        private var tail = 0f
        private var tailDecay = 0f
        private var topCoefficient = 0f
        private var bottomCoefficient = 0f
        private var framesLeft = 0

        fun start(random: Random, sampleRate: Int, level: Float, ringSeconds: Float) {
            isActive = true
            /* WHY: A real pop is one very short spike followed by a faint tail. A longer burst sounds like
             * a key being pressed */
            snap = level * SNAP
            tail = level * TAIL
            snapDecay = exp(-1f / (sampleRate * 0.00012f))
            tailDecay = exp(-1f / (sampleRate * ringSeconds * 1.3f))
            topCoefficient = LowPass.coefficient(random.nextBetween(11000f, 20000f), sampleRate)
            bottomCoefficient = LowPass.coefficient(random.nextBetween(300f, 1400f), sampleRate)
            framesLeft = (sampleRate * ringSeconds * 9f).toInt()
            pan = Pan(random.nextBetween(0.3f, 0.7f))
        }

        fun next(white: Float): Float {
            // WHY: A real crack's tail is ragged, made of many tiny fractures rather than a smooth fade
            val ragged = white * white * white * 3f
            val excitation = white * snap + ragged * tail
            snap *= snapDecay
            tail *= tailDecay
            framesLeft--
            if (framesLeft <= 0) {
                isActive = false
            }
            val sharp = excitation - bottom.next(excitation, bottomCoefficient)
            return top.next(sharp, topCoefficient)
        }

        companion object {
            private const val SNAP = 4.5f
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

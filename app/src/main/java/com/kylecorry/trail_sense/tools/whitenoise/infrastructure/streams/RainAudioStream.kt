package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.exp
import kotlin.random.Random

class RainAudioStream(seed: Int = 0) : StereoSampleStream() {

    private val random = Random(seed)
    private val leftSide = Side(seed + 1)
    private val rightSide = Side(seed + 2)
    private val intensity = SmoothRandom(random, 6f, 15f)
    private val drops = Array(MAX_DROPS) { Drop() }
    private val clock = ControlClock()

    private var gain = 0f
    private var bodyCoefficient = 0f
    private var lowCoefficient = 0f
    private var highCoefficient = 0f

    override fun nextFrame(sampleRate: Int) {
        val seconds = clock.tick(sampleRate)
        if (seconds > 0f) {
            update(seconds, sampleRate)
        }

        var leftDrops = 0f
        var rightDrops = 0f
        for (drop in drops) {
            if (drop.isActive) {
                val sample = drop.next()
                leftDrops += sample * drop.pan.left
                rightDrops += sample * drop.pan.right
            }
        }

        val leftRain = leftSide.next(bodyCoefficient, lowCoefficient, highCoefficient)
        val rightRain = rightSide.next(bodyCoefficient, lowCoefficient, highCoefficient)
        left = (leftRain * gain + leftDrops) * VOLUME
        right = (rightRain * gain + rightDrops) * VOLUME
    }

    private fun update(seconds: Float, sampleRate: Int) {
        gain = 0.85f + 0.3f * intensity.next(seconds)
        bodyCoefficient = LowPass.coefficient(500f, sampleRate)
        lowCoefficient = LowPass.coefficient(900f, sampleRate)
        highCoefficient = LowPass.coefficient(3500f, sampleRate)

        if (random.nextFloat() < DROPS_PER_SECOND * seconds) {
            drops.firstOrNull { !it.isActive }?.start(random, sampleRate)
        }
    }

    private class Side(seed: Int) {
        private val noise = FastNoise(seed)
        private val body1 = LowPass()
        private val body2 = LowPass()
        private val low = LowPass()
        private val high1 = LowPass()
        private val high2 = LowPass()

        fun next(bodyCoefficient: Float, lowCoefficient: Float, highCoefficient: Float): Float {
            val white = noise.next()
            val body = body2.next(body1.next(white, bodyCoefficient), bodyCoefficient)
            val patter = high2.next(high1.next(white - low.next(white, lowCoefficient), highCoefficient), highCoefficient)
            return body * 0.9f + patter * 0.3f
        }
    }

    private class Drop {
        var isActive = false
            private set
        var pan = Pan(0.5f)
            private set
        private var phase = 0f
        private var step = 0f
        private var amplitude = 0f
        private var attack = 0f
        private var decay = 0f

        fun start(random: Random, sampleRate: Int) {
            isActive = true
            phase = 0f
            attack = 0f
            step = (600f + random.nextFloat() * 1400f) / sampleRate
            amplitude = 0.015f + 0.05f * random.nextFloat() * random.nextFloat()
            decay = exp(-1f / (sampleRate * (0.004f + 0.008f * random.nextFloat())))
            pan = Pan(random.nextFloat())
        }

        fun next(): Float {
            attack = (attack + 0.02f).coerceAtMost(1f)
            val sample = SineTable.sine(phase) * amplitude * attack
            phase += step
            amplitude *= decay
            if (amplitude < 0.0005f) {
                isActive = false
            }
            return sample
        }
    }

    companion object {
        private const val MAX_DROPS = 12
        private const val DROPS_PER_SECOND = 25f
        private const val VOLUME = 0.8f
    }
}

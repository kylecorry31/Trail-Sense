package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.interpolation.Interpolation
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.random.Random

class OceanWavesAudioStream(seed: Int = 0) : StereoSampleStream() {

    private val random = Random(seed)
    private val sharedNoise = FastNoise(seed + 1)
    private val leftSide = Side(seed + 2)
    private val rightSide = Side(seed + 3)
    private val waves = Array(MAX_WAVES) { Wave() }
    private val floorLevel = SmoothRandom(Random(seed + 4), 1f, 4f)
    private val clock = ControlClock()

    private var secondsUntilNextWave = 0f
    private var secondsUntilSmallWave = 4f
    private var amplitude = 0f
    private var targetAmplitude = 0f
    private var lowCoefficient = 0f
    private var highCoefficient = 0f
    private var subCoefficient = 0f

    override fun nextFrame(sampleRate: Int) {
        val seconds = clock.tick(sampleRate)
        if (seconds > 0f) {
            update(seconds, sampleRate)
        }
        amplitude += (targetAmplitude - amplitude) * SMOOTHING
        val shared = sharedNoise.next()
        left = leftSide.next(shared, lowCoefficient, highCoefficient, subCoefficient) * amplitude * VOLUME
        right = rightSide.next(shared, lowCoefficient, highCoefficient, subCoefficient) * amplitude * VOLUME
    }

    private fun update(seconds: Float, sampleRate: Int) {
        lowCoefficient = LowPass.coefficient(471f, sampleRate)
        highCoefficient = LowPass.coefficient(1596f, sampleRate)
        subCoefficient = LowPass.coefficient(32f, sampleRate)

        secondsUntilNextWave -= seconds
        if (secondsUntilNextWave <= 0f) {
            val gap = random.nextBetween(8f, 10f)
            start(random.nextBetween(0f, -4f), random.nextBetween(1.15f, 1.5f))
            secondsUntilNextWave = gap
            secondsUntilSmallWave = gap * random.nextBetween(0.4f, 0.6f)
        }
        // WHY: Smaller waves often arrive between the big ones
        val wasWaiting = secondsUntilSmallWave > 0f
        secondsUntilSmallWave -= seconds
        if (wasWaiting && secondsUntilSmallWave <= 0f) {
            start(random.nextBetween(-9f, -15f), random.nextBetween(0.7f, 1.1f))
        }

        var power = decibelsToPower(Interpolation.lerp(floorLevel.next(seconds), -20f, -16f))
        for (wave in waves) {
            if (wave.isActive) {
                power += wave.update(seconds)
            }
        }
        targetAmplitude = sqrt(power)
    }

    private fun start(decibels: Float, width: Float) {
        waves.firstOrNull { !it.isActive }?.start(decibelsToPower(decibels), width)
    }

    private class Side(seed: Int) {
        private val noise = FastNoise(seed)
        private val low = Array(2) { LowPass() }
        private val high = Array(2) { LowPass() }
        private val sub = LowPass()

        fun next(shared: Float, lowCoefficient: Float, highCoefficient: Float, subCoefficient: Float): Float {
            // WHY: In the recording the two ears hear partly the same surf
            val white = shared * SHARED + noise.next() * OWN
            val body = low[1].next(low[0].next(white, lowCoefficient), lowCoefficient)
            val wash = high[1].next(high[0].next(white, highCoefficient), highCoefficient)
            val surf = body * BODY + wash * WASH
            return surf - sub.next(surf, subCoefficient)
        }
    }

    private class Wave {
        var isActive = false
            private set
        private var age = 0f
        private var peak = 0f
        private var width = 1f

        fun start(peak: Float, width: Float) {
            isActive = true
            this.peak = peak
            this.width = width
            age = 0f
        }

        fun update(seconds: Float): Float {
            age += seconds
            val distance = (age - width * LEAD) / width
            if (distance > LEAD) {
                isActive = false
            }
            return peak * exp(-distance * distance)
        }
    }

    companion object {
        private const val MAX_WAVES = 6
        private const val SMOOTHING = 0.01f
        private const val LEAD = 3.5f
        private const val SHARED = 0.775f
        private const val OWN = 0.632f
        private const val BODY = 0.92f
        private const val WASH = 0.44f
        private const val VOLUME = 1.4f
    }
}

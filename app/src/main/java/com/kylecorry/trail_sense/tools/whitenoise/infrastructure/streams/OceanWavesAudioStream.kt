package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.random.Random

class OceanWavesAudioStream(seed: Int = 0) : StereoSampleStream() {

    private val random = Random(seed)
    private val sharedNoise = WhiteNoiseSource(seed + 1)
    private val leftSurf = Surf(seed + 2)
    private val rightSurf = Surf(seed + 3)
    private val waves = VoicePool(Array(MAX_WAVES) { Wave() })
    private val calmLevel = SmoothRandom(Random(seed + 4), 1f, 4f)
    private val clock = ControlClock()

    private val nextBigWave = Countdown()
    private val nextSmallWave = Countdown(4f)
    private val amplitude = Smoother(0.01f)
    private var targetAmplitude = 0f

    override fun nextFrame(sampleRate: Int) {
        clock.onStep(sampleRate, ::update)
        val volume = amplitude.next(targetAmplitude)
        val shared = sharedNoise.next()
        left = leftSurf.next(shared, sampleRate) * volume * VOLUME
        right = rightSurf.next(shared, sampleRate) * volume * VOLUME
    }

    private fun update(seconds: Float) {
        nextBigWave.advance(seconds)
        if (nextBigWave.isDone) {
            startBigWave()
        }
        // WHY: Smaller waves often arrive between the big ones
        if (nextSmallWave.advance(seconds)) {
            startSmallWave()
        }

        var power = decibelsToPower(calmLevel.next(seconds, -20f, -16f))
        waves.forEachActive { power += it.advance(seconds) }
        targetAmplitude = sqrt(power)
    }

    private fun startBigWave() {
        val gap = random.nextBetween(8f, 10f)
        start(random.nextBetween(0f, -4f), random.nextBetween(1.15f, 1.5f))
        nextBigWave.restart(gap)
        nextSmallWave.restart(gap * random.nextBetween(0.4f, 0.6f))
    }

    private fun startSmallWave() {
        start(random.nextBetween(-9f, -15f), random.nextBetween(0.7f, 1.1f))
    }

    private fun start(decibels: Float, width: Float) {
        waves.startIdle { it.start(decibelsToPower(decibels), width) }
    }

    /**
     * The sound of the water, before the waves make it louder and quieter
     */
    private class Surf(seed: Int) {
        private val noise = WhiteNoiseSource(seed)
        private val ears = PowerBlend(sharedPower = 0.6f)
        private val body = LowPass(471f, poles = 2)
        private val wash = LowPass(1596f, poles = 2)
        private val rumbleCut = HighPass(32f)

        fun next(shared: Float, sampleRate: Int): Float {
            // WHY: In the recording the two ears hear partly the same surf
            val white = ears.mix(shared, noise.next())
            val surf = body.next(white, sampleRate) * BODY + wash.next(white, sampleRate) * WASH
            return rumbleCut.next(surf, sampleRate)
        }
    }

    private class Wave : Voice() {
        private var age = 0f
        private var peak = 0f
        private var width = 1f

        fun start(peak: Float, width: Float) {
            isActive = true
            this.peak = peak
            this.width = width
            age = 0f
        }

        /**
         * @return the power of the wave after this much more time
         */
        fun advance(seconds: Float): Float {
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
        private const val LEAD = 3.5f
        private const val BODY = 0.92f
        private const val WASH = 0.44f
        private const val VOLUME = 1.4f
    }
}

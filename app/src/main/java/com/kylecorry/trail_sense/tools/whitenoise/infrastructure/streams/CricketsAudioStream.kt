package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

class CricketsAudioStream(seed: Int = 0) : StereoSampleStream() {

    private val random = Random(seed + 5)
    private val swell = SmoothRandom(random, 4f, 10f)

    private val near = Cricket(position = 0.4f, pitch = 1f, nearness = 1f, delaySeconds = 0f)
    private val far = arrayOf(
        Cricket(position = 0.8f, pitch = 0.94f, nearness = 0.3f, delaySeconds = 0.42f),
        Cricket(position = 0.175f, pitch = 1.06f, nearness = 0.22f, delaySeconds = 0.33f),
        Cricket(position = 0.625f, pitch = 0.9f, nearness = 0.18f, delaySeconds = 0.52f)
    )

    private var frame = 0
    private var cycleFrames = 0
    private var nearVolume = 0f
    private var visitor = 0
    private var visitorVolume = 0f
    private var visitSeconds = 0f
    private var secondsIntoVisit = 0f

    override fun nextFrame(sampleRate: Int) {
        if (frame >= cycleFrames) {
            startCycle(sampleRate)
        }
        val visiting = far[visitor]
        setPanned(near.next(frame, nearVolume, sampleRate), near.pan)
        addPanned(visiting.next(frame, visitorVolume, sampleRate), visiting.pan)
        frame++
    }

    private fun startCycle(sampleRate: Int) {
        val seconds = CYCLE_SECONDS * random.nextBetween(0.98f, 1.02f)
        frame = 0
        cycleFrames = (seconds * sampleRate).toInt()
        nearVolume = swell.next(seconds, 0.75f, 1f)
        updateVisitor(seconds)
    }

    /**
     * One of the far crickets at a time gets louder and then fades away again
     */
    private fun updateVisitor(seconds: Float) {
        secondsIntoVisit += seconds
        if (secondsIntoVisit >= visitSeconds) {
            secondsIntoVisit = 0f
            visitSeconds = random.nextBetween(20f, 40f)
            visitor = (visitor + 1 + random.nextInt(far.size - 1)) % far.size
        }
        val arrival = sin(PI.toFloat() * secondsIntoVisit / visitSeconds)
        visitorVolume = far[visitor].nearness * (arrival * 1.6f - 0.3f).coerceIn(0f, 1f)
    }

    private class Cricket(
        position: Float,
        private val pitch: Float,
        val nearness: Float,
        private val delaySeconds: Float
    ) {
        val pan = Pan(position)

        private var tone = FloatArray(0)
        private var toneIndex = 0

        fun next(cycleFrame: Int, volume: Float, sampleRate: Int): Float {
            if (tone.isEmpty()) {
                tone = createTone(sampleRate)
            }
            val sample = tone[toneIndex] * getChirpEnvelope(cycleFrame, sampleRate) * volume * LEVEL
            toneIndex = (toneIndex + 1) % tone.size
            return sample
        }

        private fun getChirpEnvelope(cycleFrame: Int, sampleRate: Int): Float {
            val periodFrames = (PULSE_PERIOD_SECONDS * sampleRate).toInt()
            val chirpFrame = cycleFrame - (delaySeconds * sampleRate).toInt()
            val pulseFrame = chirpFrame % periodFrames
            val isInPulse = chirpFrame >= 0 && chirpFrame < PULSES * periodFrames && pulseFrame < tone.size
            return if (isInPulse) SineTable.bump(pulseFrame / tone.size.toFloat()) else 0f
        }

        // WHY: Closely spaced tones beat against each other like a cricket's wings, which one tone can't
        private fun createTone(sampleRate: Int): FloatArray {
            val frequencies = DoubleArray(TONES) {
                LOW_FREQUENCY * (HIGH_FREQUENCY / LOW_FREQUENCY).pow(it / (TONES - 1.0))
            }
            val loudness = frequencies.map { (it - LOW_FREQUENCY) / (HIGH_FREQUENCY - LOW_FREQUENCY) }
            val total = loudness.sum()
            return FloatArray((PULSE_SECONDS * sampleRate).toInt()) { i ->
                var sum = 0.0
                for (tone in frequencies.indices) {
                    val phase = (1 - loudness[tone]) * 2 * PI
                    sum += loudness[tone] * sin(2 * PI * frequencies[tone] * pitch * i / sampleRate + phase)
                }
                (sum / total).toFloat()
            }
        }
    }

    companion object {
        private const val TONES = 10
        private const val LOW_FREQUENCY = 4200.0
        private const val HIGH_FREQUENCY = 5000.0
        private const val LEVEL = 0.3f
        private const val CYCLE_SECONDS = 0.85f
        private const val PULSES = 3
        private const val PULSE_SECONDS = 0.04f
        private const val PULSE_PERIOD_SECONDS = 0.05f
    }
}

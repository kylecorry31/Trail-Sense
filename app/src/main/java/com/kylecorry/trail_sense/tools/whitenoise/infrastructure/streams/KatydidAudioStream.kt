package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class KatydidAudioStream(seed: Int = 0) : StereoSampleStream() {

    private val random = Random(seed)
    private val callers = arrayOf(Caller(seed + 1), Caller(seed + 2))

    private var isPrepared = false

    private var waitFrames = 0
    private var frame = 0
    private var pulsesLeft = 0
    private var level = 0f
    private var pan = Pan(0.5f)
    private var caller = 0
    private var echo = 0f
    private var toothPhase = 0f
    private var toothRate = 0f
    private var callRate = 0f
    private var sampleRate = 44100
    private var ragged = 0f
    private var raggedCoefficient = 0f
    private var raggedGain = 0f
    private var slowRagged = 0f
    private var slowCoefficient = 0f
    private val scrapeNoise = FastNoise(seed + 5)
    private var echoDecay = 0f

    override fun nextFrame(sampleRate: Int) {
        if (!isPrepared) {
            isPrepared = true
            this.sampleRate = sampleRate
            raggedCoefficient = LowPass.coefficient(RAGGED_CUTOFF, sampleRate)
            slowCoefficient = LowPass.coefficient(SLOW_CUTOFF, sampleRate)
            // WHY: Scales the filtered noise to a deviation of 1, as the input's variance is one third
            raggedGain = sqrt(3f * (2f - raggedCoefficient) / raggedCoefficient)
            for (voice in callers) {
                voice.prepare(sampleRate)
            }
            waitFrames = sampleRate / 2
            echoDecay = exp(-1f / (sampleRate * ECHO_SECONDS))
        }

        var pulse = 0f
        if (waitFrames > 0) {
            waitFrames--
            if (waitFrames == 0) {
                startCall()
            }
        } else {
            pulse = pulseEnvelope(frame / sampleRate.toFloat()) * level
            frame++
            if (frame >= (PULSE_PERIOD_SECONDS * sampleRate).toInt()) {
                frame = 0
                pulsesLeft--
                if (pulsesLeft == 0) {
                    waitFrames = (pick(SILENCES) * sampleRate).toInt()
                }
            }
        }

        // WHY: Echoes off the trees fill in the gaps between the pulses of a distant call
        echo = maxOf(pulse, echo * echoDecay)
        val envelope = (pulse + (echo - pulse) * ECHO) * scrape()

        var l = 0f
        var r = 0f
        for (i in callers.indices) {
            val sample = callers[i].next(if (i == caller) envelope else 0f)
            l += sample * pan.left
            r += sample * pan.right
        }
        left = l
        right = r
    }

    /* WHY: The wing is scraped unevenly over a row of teeth. An even flutter sounds like a tone, and no
     * flutter sounds like a shaker */
    private fun scrape(): Float {
        toothPhase += toothRate / sampleRate
        if (toothPhase >= 1f) {
            toothPhase -= 1f
            toothRate = callRate * (0.88f + 0.24f * random.nextFloat())
        }
        ragged += raggedCoefficient * (scrapeNoise.next() - ragged)
        // WHY: Slow unevenness is heard as grit, so only the fast part is kept
        slowRagged += slowCoefficient * (ragged - slowRagged)
        val teeth = 1f + FLUTTER * SineTable.sine(toothPhase) + RAGGEDNESS * (ragged - slowRagged) * raggedGain
        return teeth.coerceAtLeast(0f)
    }

    private fun startCall() {
        frame = 0
        val chance = random.nextFloat()
        pulsesLeft = MINIMUM_PULSES + PULSE_CHANCES.indexOfFirst { chance <= it }.coerceAtLeast(0)
        level = 10f.pow((pick(DECIBELS) - LOUDEST_DECIBELS) / 20f)
        caller = random.nextInt(callers.size)
        callRate = 115f + 25f * random.nextFloat()
        toothRate = callRate
        pan = Pan(0.15f + 0.7f * random.nextFloat())
    }

    /**
     * @param values the 10th, 25th, 50th, 75th, and 90th percentiles
     */
    private fun pick(values: FloatArray): Float {
        val position = random.nextFloat() * (values.size - 1)
        val index = position.toInt().coerceAtMost(values.size - 2)
        return values[index] + (values[index + 1] - values[index]) * (position - index)
    }

    private fun pulseEnvelope(seconds: Float): Float {
        return when {
            seconds < RISE_SECONDS -> (seconds / RISE_SECONDS).pow(1.6f)
            seconds < PULSE_SECONDS -> {
                val fade = (PULSE_SECONDS - seconds) / (PULSE_SECONDS - RISE_SECONDS)
                exp(-(seconds - RISE_SECONDS) / FALL_SECONDS) * fade.coerceAtMost(1f)
            }

            else -> 0f
        }
    }

    private class Caller(seed: Int) {
        private val noises = Array(6) { FastNoise(seed + 100 * it) }
        private val bands = arrayOf(
            NoiseBand(8300f, 1300f, LEVEL),
            NoiseBand(9300f, 1400f, LEVEL),
            NoiseBand(10400f, 1500f, LEVEL * 0.85f),
            NoiseBand(11800f, 2200f, LEVEL * 0.62f),
            NoiseBand(13400f, 2800f, LEVEL * 0.3f),
            NoiseBand(9500f, 7000f, LEVEL * 0.55f)
        )

        fun prepare(sampleRate: Int) {
            for (band in bands) {
                band.prepare(sampleRate)
            }
        }

        fun next(amplitude: Float): Float {
            var total = 0f
            for (i in bands.indices) {
                total += bands[i].next(noises[i].next(), amplitude)
            }
            return total
        }
    }

    companion object {
        private const val MINIMUM_PULSES = 3
        private const val LEVEL = 0.12f
        private const val RISE_SECONDS = 0.055f
        private const val FALL_SECONDS = 0.035f
        private const val PULSE_SECONDS = 0.11f
        private const val PULSE_PERIOD_SECONDS = 0.125f
        private const val LOUDEST_DECIBELS = 20f
        private const val ECHO = 0.86f
        private const val FLUTTER = 0.18f
        private const val RAGGEDNESS = 0.16f
        private const val RAGGED_CUTOFF = 500f
        private const val SLOW_CUTOFF = 120f
        private const val ECHO_SECONDS = 0.09f
        private val SILENCES = floatArrayOf(0.5f, 1f, 1.6f, 2.5f, 3.3f)
        private val DECIBELS = floatArrayOf(6f, 8.5f, 12f, 15.5f, 20f)

        // WHY: The share of recorded calls with 3 to 5 pulses that had at most 3, 4, and 5
        private val PULSE_CHANCES = floatArrayOf(0.24f, 0.57f, 1f)
    }
}

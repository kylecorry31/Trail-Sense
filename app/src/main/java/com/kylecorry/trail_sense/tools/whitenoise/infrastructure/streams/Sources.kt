package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.PI
import kotlin.math.sin

class WhiteNoiseSource(seed: Int) {
    private var state = seed * 747796405 + 1

    /**
     * Uniform in [-1, 1)
     */
    fun next(): Float {
        state = state xor (state shl 13)
        state = state xor (state ushr 17)
        state = state xor (state shl 5)
        return state * (1f / Int.MAX_VALUE)
    }
}

object SineTable {
    private const val SIZE = 4096
    private val values = FloatArray(SIZE) { sin(2 * PI * it / SIZE).toFloat() }

    /**
     * @param phase in cycles, must not be negative
     */
    fun sine(phase: Float): Float {
        return values[(phase * SIZE).toInt() and (SIZE - 1)]
    }

    /**
     * The shape of cosineBump, cheap enough to run on every sample
     *
     * @param progress from 0 (the start of the bump) to 1 (the end)
     */
    fun bump(progress: Float): Float {
        return sine(progress * 0.5f)
    }
}

class SineOscillator(var frequency: Float = 0f) {
    // WHY: A float loses precision quickly, which would let harmonics drift apart
    private var phase = 0.0

    fun start(frequency: Float) {
        this.frequency = frequency
        phase = 0.0
    }

    fun next(sampleRate: Int): Float {
        val sample = SineTable.sine(phase.toFloat())
        phase += frequency / sampleRate.toDouble()
        if (phase >= 1.0) {
            phase -= 1.0
        }
        return sample
    }
}

/**
 * A sine whose loudness and pitch follow lines traced from a recording
 *
 * @param times when each point happens, in seconds, from earliest to latest
 */
class TracedTone(val times: FloatArray, private val shape: FloatArray, hertz: FloatArray) {
    private val levels = shape.copyOf()
    private val loudness = BreakpointEnvelope(times, levels)
    private val pitch = BreakpointEnvelope(times, hertz)
    private val oscillator = SineOscillator()

    var level = 0f
        private set
    var hertz = 0f
        private set

    fun restart() {
        loudness.restart()
        pitch.restart()
    }

    /**
     * Makes a point louder or quieter than it was traced, until it is scaled again
     */
    fun scale(point: Int, gain: Float) {
        levels[point] = shape[point] * gain
    }

    fun next(time: Float, sampleRate: Int): Float {
        if (time < times.first() || time >= times.last()) {
            level = 0f
            return 0f
        }
        level = loudness.value(time)
        hertz = pitch.value(time)
        oscillator.frequency = hertz
        return level * oscillator.next(sampleRate)
    }
}

/**
 * A short sine which swells and fades, such as a distant chirp or peep
 */
class ToneBurst {
    private val oscillator = SineOscillator()
    private var elapsed = 0f
    private var seconds = 0f
    private var volume = 0f
    private var hertz = 0f
    private var glide = 0f
    private var arch = 0f

    /**
     * @param glide the hertz the pitch rises over the burst, negative to fall
     * @param arch the hertz the pitch bulges up in the middle, negative to dip
     */
    fun start(seconds: Float, volume: Float, hertz: Float, glide: Float = 0f, arch: Float = 0f) {
        elapsed = 0f
        this.seconds = seconds
        this.volume = volume
        this.hertz = hertz
        this.glide = glide
        this.arch = arch
    }

    fun next(sampleRate: Int): Float {
        if (elapsed >= seconds) {
            return 0f
        }
        val progress = elapsed / seconds
        elapsed += 1f / sampleRate
        val swell = SineTable.bump(progress)
        oscillator.frequency = hertz + glide * (progress - 0.5f) + arch * (swell - AVERAGE_SWELL)
        return oscillator.next(sampleRate) * swell * swell * volume
    }

    private companion object {
        const val AVERAGE_SWELL = 0.64f
    }
}

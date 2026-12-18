package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

class PrimitivesTest {

    @Test
    fun countdownFinishesOnce() {
        val countdown = Countdown(1f)

        assertFalse(countdown.advance(0.6f))
        assertTrue(countdown.advance(0.6f))
        assertFalse(countdown.advance(0.6f))
        assertTrue(countdown.isDone)

        countdown.restart(1f)
        assertFalse(countdown.isDone)
    }

    @Test
    fun voicePoolOnlyStartsIdleVoices() {
        val pool = VoicePool(Array(2) { TestVoice() })
        var started = 0

        repeat(3) {
            pool.startIdle {
                it.play()
                started++
            }
        }
        var active = 0
        pool.forEachActive { active++ }

        assertEquals(2, started)
        assertEquals(2, active)
    }

    @Test
    fun filtersSplitASteadySignal() {
        val low = LowPass(1000f, poles = 2)
        val high = HighPass(1000f)

        var lowSample = 0f
        var highSample = 0f
        repeat(1000) {
            lowSample = low.next(1f, 44100)
            highSample = high.next(1f, 44100)
        }

        assertEquals(1f, lowSample, 0.001f)
        assertEquals(0f, highSample, 0.001f)
    }

    @Test
    fun decaysToAboutAThirdAfterItsTime() {
        val envelope = DecayEnvelope()
        envelope.start(1f, 0.1f, 1000)

        assertEquals(1f, envelope.next())
        repeat(99) { envelope.next() }

        assertEquals(0.368f, envelope.level, 0.001f)
    }

    @Test
    fun scalesAmplitudesToAPower() {
        val amplitudes = floatArrayOf(3f, 4f)

        amplitudes.scaleToPower(100f)

        assertArrayEquals(floatArrayOf(6f, 8f), amplitudes, 0.001f)
    }

    @Test
    fun oscillatorRepeatsEveryCycle() {
        val oscillator = SineOscillator(250f)

        val samples = FloatArray(6) { oscillator.next(1000) }

        assertArrayEquals(floatArrayOf(0f, 1f, 0f, -1f, 0f, 1f), samples, 0.001f)
    }

    @Test
    fun blendKeepsThePower() {
        val blend = PowerBlend(sharedPower = 0.36f)

        assertEquals(0.6f, blend.mix(1f, 0f), 0.001f)
        assertEquals(0.8f, blend.mix(0f, 1f), 0.001f)
    }

    @Test
    fun softLimitOnlyRoundsOffPeaks() {
        assertEquals(0.5f, softLimit(0.5f, 0.8f))
        assertEquals(-0.5f, softLimit(-0.5f, 0.8f))
        assertTrue(softLimit(3f, 0.8f) in 0.99f..1f)
        assertTrue(softLimit(-3f, 0.8f) in -1f..-0.99f)
    }

    @Test
    fun smootherStartsFromItsInitialValue() {
        val smoother = Smoother(0.5f, 2f)

        assertEquals(3f, smoother.next(4f))
        assertEquals(3.5f, smoother.next(4f))
    }

    @Test
    fun breakpointEnvelopeFollowsItsPoints() {
        val envelope = BreakpointEnvelope(floatArrayOf(1f, 2f, 4f), floatArrayOf(10f, 20f, 0f))

        assertEquals(0f, envelope.value(0.5f))
        assertEquals(15f, envelope.value(1.5f))
        assertEquals(10f, envelope.value(3f))
        assertEquals(0f, envelope.value(5f))

        envelope.restart()
        assertEquals(15f, envelope.value(1.5f))
    }

    @Test
    fun tracedToneIsOnlyHeardBetweenItsPoints() {
        val tone = TracedTone(floatArrayOf(0f, 1f), floatArrayOf(0.5f, 0.5f), floatArrayOf(100f, 200f))
        tone.scale(0, 2f)
        tone.scale(1, 2f)

        tone.next(0.5f, 44100)
        assertEquals(1f, tone.level)
        assertEquals(150f, tone.hertz)

        assertEquals(0f, tone.next(1.5f, 44100))
        assertEquals(0f, tone.level)
    }

    @Test
    fun toneBurstEndsAfterItsTime() {
        val burst = ToneBurst()
        assertEquals(0f, burst.next(1000))

        burst.start(0.01f, 1f, 100f)
        val heard = List(20) { burst.next(1000) }

        assertTrue(heard.take(10).any { it != 0f })
        assertTrue(heard.drop(11).all { it == 0f })
    }

    @Test
    fun toneTailFadesAfterItsInputStops() {
        val tail = ToneTail(
            Random(1),
            hertz = 100f,
            fadeDecibelsPerSecond = 60f,
            feedPerSecond = 10f,
            flutterDecibels = 0f,
            flutterSeconds = 0.1f
        )
        repeat(1000) { tail.next(1f, 1000) }

        val early = (0 until 100).maxOf { abs(tail.next(0f, 1000)) }
        repeat(900) { tail.next(0f, 1000) }
        val late = (0 until 100).maxOf { abs(tail.next(0f, 1000)) }

        assertTrue(early > 0.1f)
        assertEquals(0.001f, late / early, 0.0002f)
    }

    @Test
    fun flutterWithMoreMemoryChangesMoreSlowly() {
        fun averageStep(memory: Float): Float {
            val flutter = Flutter(WhiteNoiseSource(1), memory)
            val values = List(10000) { flutter.next() }
            return values.zipWithNext { before, after -> abs(after - before) }.average().toFloat()
        }

        assertTrue(averageStep(0.96f) < averageStep(0.5f) / 2)
    }

    @Test
    fun wanderSpreadsAboutOneAroundZero() {
        val wander = Wander(WhiteNoiseSource(1), 1f)
        val values = List(200000) { wander.next(0.01f) }
        val mean = values.average()
        val deviation = sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size)

        assertEquals(0.0, mean, 0.15)
        assertEquals(1.0, deviation, 0.15)
    }

    @Test
    fun slowerWanderChangesMoreSlowly() {
        fun averageStep(hertz: Float): Float {
            val wander = Wander(WhiteNoiseSource(1), hertz)
            val values = List(10000) { wander.next(0.01f) }
            return values.zipWithNext { before, after -> abs(after - before) }.average().toFloat()
        }

        assertTrue(averageStep(0.2f) < averageStep(2f) / 2)
    }

    @Test
    fun autoregressionRingsDownFromEarlierValues() {
        val autoregression = Autoregression(WhiteNoiseSource(1), floatArrayOf(0.5f, 0.25f), 1f)
        val silent = Autoregression(WhiteNoiseSource(1), floatArrayOf(0f, 0f), 1f)
        val noise = List(3) { silent.next() }

        val values = List(3) { autoregression.next() }

        assertEquals(noise[0], values[0], 0.0001f)
        assertEquals(noise[1] + 0.5f * values[0], values[1], 0.0001f)
        assertEquals(noise[2] + 0.5f * values[1] + 0.25f * values[0], values[2], 0.0001f)
    }

    @Test
    fun clicksAreShortAndNearTheirLevel() {
        val clicks = Clicks(WhiteNoiseSource(1), Random(1), 20f, 0.5f, 0f, 0.001f)

        val samples = FloatArray(44100) { clicks.next(44100) }

        val loud = samples.count { abs(it) > 0.05f }
        assertTrue(loud in 200..2000)
        assertTrue(samples.all { abs(it) <= 0.5f })
    }

    private class TestVoice : Voice() {
        fun play() {
            isActive = true
        }
    }
}

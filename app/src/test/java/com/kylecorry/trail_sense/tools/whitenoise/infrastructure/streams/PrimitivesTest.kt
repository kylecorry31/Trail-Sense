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
    fun `countdown finishes once`() {
        val countdown = Countdown(1f)

        assertFalse(countdown.advance(0.6f))
        assertTrue(countdown.advance(0.6f))
        assertFalse(countdown.advance(0.6f))
        assertTrue(countdown.isDone)

        countdown.restart(1f)
        assertFalse(countdown.isDone)
    }

    @Test
    fun `voice pool only starts idle voices`() {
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
    fun `filters split a steady signal`() {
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
    fun `a resonator falls silent and can be struck again`() {
        val mode = Resonator(5000f, 7f)
        mode.tune(44100)
        assertTrue(mode.isSilent)
        val first = mode.next(1f)
        assertTrue(first > 0f)
        assertFalse(mode.isSilent)
        repeat(1000) { mode.next(0f) }
        assertTrue(mode.isSilent)
        assertEquals(first, mode.next(1f))
    }

    @Test
    fun `decays to about a third after its time`() {
        val envelope = DecayEnvelope()
        envelope.start(1f, 0.1f, 1000)

        assertEquals(1f, envelope.next())
        repeat(99) { envelope.next() }

        assertEquals(0.368f, envelope.level, 0.001f)
    }

    @Test
    fun `scales amplitudes to a power`() {
        val amplitudes = floatArrayOf(3f, 4f)

        amplitudes.scaleToPower(100f)

        assertArrayEquals(floatArrayOf(6f, 8f), amplitudes, 0.001f)
    }

    @Test
    fun `oscillator repeats every cycle`() {
        val oscillator = SineOscillator(250f)

        val samples = FloatArray(6) { oscillator.next(1000) }

        assertArrayEquals(floatArrayOf(0f, 1f, 0f, -1f, 0f, 1f), samples, 0.001f)
    }

    @Test
    fun `blend keeps the power`() {
        val blend = PowerBlend(sharedPower = 0.36f)

        assertEquals(0.6f, blend.mix(1f, 0f), 0.001f)
        assertEquals(0.8f, blend.mix(0f, 1f), 0.001f)
    }

    @Test
    fun `soft limit only rounds off peaks`() {
        assertEquals(0.5f, softLimit(0.5f, 0.8f))
        assertEquals(-0.5f, softLimit(-0.5f, 0.8f))
        assertTrue(softLimit(3f, 0.8f) in 0.99f..1f)
        assertTrue(softLimit(-3f, 0.8f) in -1f..-0.99f)
    }

    @Test
    fun `smoother starts from its initial value`() {
        val smoother = Smoother(0.5f, 2f)

        assertEquals(3f, smoother.next(4f))
        assertEquals(3.5f, smoother.next(4f))
    }

    @Test
    fun `tone tail fades after its input stops`() {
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
    fun `wander spreads about one around zero`() {
        val wander = Wander(WhiteNoiseSource(1), 1f)
        val values = List(200000) { wander.next(0.01f) }
        val mean = values.average()
        val deviation = sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size)

        assertEquals(0.0, mean, 0.15)
        assertEquals(1.0, deviation, 0.15)
    }

    @Test
    fun `slower wander changes more slowly`() {
        fun averageStep(hertz: Float): Float {
            val wander = Wander(WhiteNoiseSource(1), hertz)
            val values = List(10000) { wander.next(0.01f) }
            return values.zipWithNext { before, after -> abs(after - before) }.average().toFloat()
        }

        assertTrue(averageStep(0.2f) < averageStep(2f) / 2)
    }

    private class TestVoice : Voice() {
        fun play() {
            isActive = true
        }
    }
}

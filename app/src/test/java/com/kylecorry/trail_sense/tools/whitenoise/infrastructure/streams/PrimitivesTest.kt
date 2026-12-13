package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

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
    fun attackRampsUpToFullLevel() {
        val attack = AttackRamp()
        attack.start(0.004f, 1000)

        val levels = FloatArray(6) { attack.next() }

        assertArrayEquals(floatArrayOf(0.25f, 0.5f, 0.75f, 1f, 1f, 1f), levels, 0.001f)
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

    private class TestVoice : Voice() {
        fun play() {
            isActive = true
        }
    }
}

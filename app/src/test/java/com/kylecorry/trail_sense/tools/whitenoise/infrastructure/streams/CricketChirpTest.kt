package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.random.Random

class CricketChirpTest {

    @Test
    fun `four wing strokes ring down before the next chirp`() {
        val chirp = CricketChirp(Random(13))
        var strokes = 0
        var closing = false
        repeat(44100 / 3) {
            val sample = chirp.next(44100)
            if (chirp.steadyLevel > 0f && !closing) strokes++
            closing = chirp.steadyLevel > 0f
            if (chirp.seconds > 0.17f) assertEquals(0f, sample)
        }
        assertEquals(4, strokes)
    }

    @Test
    fun `the wing drops in pitch under load and rings after contact`() {
        val chirp = CricketChirp(Random(13))
        var previous = 0f
        var freeCycles = 0
        var loadedCycles = 0
        var ringing = 0f
        repeat(10000) {
            val time = chirp.seconds
            val sample = chirp.next(44100)
            if (previous <= 0f && sample > 0f) {
                if (time in 0.125f..0.133f) freeCycles++
                if (time in 0.142f..0.150f) loadedCycles++
            }
            if (time in 0.151f..0.154f) ringing = maxOf(ringing, abs(sample))
            previous = sample
        }
        assertTrue(freeCycles > loadedCycles)
        assertTrue(ringing > 0.01f)
    }
}

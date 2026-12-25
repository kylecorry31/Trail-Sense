package com.kylecorry.trail_sense.tools.tides.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WaveMotionTest {

    private val waves = WaveMotion()

    @Test
    fun wavesAreStillUntilStarted() {
        waves.advance(FRAME_MILLIS)

        assertFalse(waves.isMoving)
        assertEquals(0.0, waves.position)
    }

    @Test
    fun wavesSlowToAStopWithoutAJump() {
        waves.start()

        val distances = getFrameDistances()

        assertFalse(waves.isMoving)
        assertTrue(distances.size * FRAME_MILLIS < 3000)
        distances.zipWithNext().forEach { (first, second) -> assertEquals(first, second, 0.001) }
        assertEquals(0.0, distances.last(), 0.001)
    }

    @Test
    fun wavesFlattenAsTheySlowDown() {
        val stillHeight = waves.height
        waves.start()
        val heights = mutableListOf(stillHeight)
        while (waves.isMoving && heights.size < 1000) {
            waves.advance(FRAME_MILLIS)
            heights.add(waves.height)
        }

        assertTrue(stillHeight < 0.2f)
        assertEquals(1f, heights.max(), 0.0001f)
        assertEquals(stillHeight, heights.last(), 0.0001f)
        heights.zipWithNext().forEach { (first, second) -> assertEquals(first, second, 0.08f) }
    }

    @Test
    fun wavesKeepMovingWhenRestarted() {
        waves.start()
        repeat(200) {
            waves.start()
            waves.advance(FRAME_MILLIS)
        }
        val position = waves.position

        waves.advance(FRAME_MILLIS)

        assertTrue(waves.isMoving)
        assertEquals(position + FRAME_MILLIS / 1000.0, waves.position, 0.0001)
    }

    private fun getFrameDistances(): List<Double> {
        val distances = mutableListOf<Double>()
        while (waves.isMoving && distances.size < 1000) {
            val start = waves.position
            waves.advance(FRAME_MILLIS)
            distances.add(waves.position - start)
        }
        return distances
    }

    private companion object {
        const val FRAME_MILLIS = 16L
    }
}

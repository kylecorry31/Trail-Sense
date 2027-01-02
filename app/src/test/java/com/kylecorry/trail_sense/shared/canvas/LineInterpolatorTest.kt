package com.kylecorry.trail_sense.shared.canvas

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LineInterpolatorTest {

    private fun assertUnchanged(line: List<Float>, elevations: List<Float>) {
        val output = mutableListOf<Float>()
        val outputElevations = mutableListOf<Float>()
        LineInterpolator().increaseResolution(line, output, 1f, elevations, outputElevations)
        assertEquals(line, output)
        assertEquals(elevations, outputElevations)
    }

    @Test
    fun `an empty line stays empty`() {
        assertUnchanged(emptyList(), emptyList())
    }

    @Test
    fun `a missing endpoint leaves the entire line unchanged`() {
        assertUnchanged(listOf(0f, 0f, 5f, 0f, 8f, 0f), listOf(1f, 2f, 3f))
    }

    @Test
    fun `a missing elevation leaves the entire line unchanged`() {
        assertUnchanged(listOf(0f, 0f, 5f, 0f), listOf(1f))
    }

    @Test
    fun `segments can be subdivided without elevations`() {
        val output = mutableListOf<Float>()
        LineInterpolator().increaseResolution(listOf(0f, 0f, 2f, 0f), output, 1f)
        assertEquals(listOf(0f, 0f, 1f, 0f, 1f, 0f, 2f, 0f), output)
    }
}

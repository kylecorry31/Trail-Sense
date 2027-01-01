package com.kylecorry.trail_sense.shared.dem

import com.kylecorry.andromeda.bitmaps.FloatBitmap
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ContourTracerTest {

    @Test
    fun `traces an open line across the grid`() {
        val lines = trace(
            5f,
            floatArrayOf(0f, 10f, 20f),
            floatArrayOf(0f, 10f, 20f),
            floatArrayOf(0f, 10f, 20f)
        )

        assertEquals(1, lines.size)
        assertArrayEquals(floatArrayOf(0.5f, 0f, 0.5f, 1f, 0.5f, 2f), lines[0])
    }

    @Test
    fun `closes a line around a summit`() {
        val lines = trace(
            5f,
            floatArrayOf(0f, 0f, 0f),
            floatArrayOf(0f, 10f, 0f),
            floatArrayOf(0f, 0f, 0f)
        )

        assertEquals(1, lines.size)
        assertEquals(
            listOf(0.5f to 1f, 1f to 0.5f, 1.5f to 1f, 1f to 1.5f).toSet(),
            getPoints(lines[0]).toSet()
        )
        assertEquals(5, getPoints(lines[0]).size)
        assertEquals(getPoints(lines[0]).first(), getPoints(lines[0]).last())
    }

    @Test
    fun `separates the low corners of a saddle`() {
        val lines = trace(
            5f,
            floatArrayOf(10f, 0f),
            floatArrayOf(0f, 10f)
        )

        assertEquals(
            setOf(
                setOf(0.5f to 0f, 1f to 0.5f),
                setOf(0f to 0.5f, 0.5f to 1f)
            ),
            lines.map { getPoints(it).toSet() }.toSet()
        )
    }

    @Test
    fun `can trace several elevations`() {
        val tracer = ContourTracer(
            toBitmap(
                floatArrayOf(0f, 10f, 20f),
                floatArrayOf(0f, 10f, 20f)
            )
        )

        assertArrayEquals(floatArrayOf(0.5f, 0f, 0.5f, 1f), tracer.trace(5f).single())
        assertArrayEquals(floatArrayOf(1.5f, 0f, 1.5f, 1f), tracer.trace(15f).single())
        assertTrue(tracer.trace(25f).isEmpty())
    }

    private fun trace(threshold: Float, vararg rows: FloatArray): List<FloatArray> {
        return ContourTracer(toBitmap(*rows)).trace(threshold)
    }

    private fun toBitmap(vararg rows: FloatArray): FloatBitmap {
        val bitmap = FloatBitmap(rows[0].size, rows.size, 1)
        rows.forEachIndexed { y, row -> row.forEachIndexed { x, value -> bitmap.set(x, y, 0, value) } }
        return bitmap
    }

    private fun getPoints(line: FloatArray): List<Pair<Float, Float>> {
        return line.toList().chunked(2) { it[0] to it[1] }
    }
}

package com.kylecorry.trail_sense.shared.dem

import com.kylecorry.andromeda.bitmaps.FloatBitmap
import com.kylecorry.lynx.anyBoolean
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.sol.math.arithmetic.Arithmetic
import kotlin.math.floor
import org.junit.jupiter.api.Test

/**
 * Drawing contour lines from a grid of elevations.
 * Generated: grids from 2x2 to 8x8 with elevations 0 to 4, which gives many flat areas and saddles,
 * and contour elevations both equal to grid values and between them.
 */
class ContourTracerPropertyTest {

    // A grid of elevations and the contour elevation to trace
    private class Terrain(val width: Int, val height: Int, val elevations: List<Int>, val threshold: Float) {
        fun elevationAt(x: Int, y: Int) = elevations[y * width + x].toFloat()

        // The traced lines, each a list of (x, y) positions in grid units
        fun contours(): List<List<Pair<Float, Float>>> {
            val bitmap = FloatBitmap(width, height, 1)
            for (y in 0 until height) {
                for (x in 0 until width) {
                    bitmap.set(x, y, 0, elevationAt(x, y))
                }
            }
            return ContourTracer(bitmap).trace(threshold).map { line ->
                line.toList().chunked(2) { (x, y) -> x to y }
            }
        }

        override fun toString() = "Terrain(width=$width, elevations=$elevations, threshold=$threshold)"
    }

    private fun anyTerrain() = anyValue {
        val width = anyInt(2, 8).value
        val height = anyInt(2, 8).value
        val elevations = List(width * height) { anyInt(0, 4).value }
        Terrain(width, height, elevations, anyInt(0, 4).value + if (anyBoolean().value) 0.5f else 0f)
    }

    /**
     * The elevation at any position, blended from the four surrounding grid points (bilinear).
     * Computed here independently of the tracer.
     */
    private fun Terrain.interpolate(point: Pair<Float, Float>): Float {
        val (x, y) = point
        val x0 = floor(x).toInt()
        val y0 = floor(y).toInt()
        val x1 = minOf(x0 + 1, width - 1)
        val y1 = minOf(y0 + 1, height - 1)
        val top = elevationAt(x0, y0) + (x - x0) * (elevationAt(x1, y0) - elevationAt(x0, y0))
        val bottom = elevationAt(x0, y1) + (x - x0) * (elevationAt(x1, y1) - elevationAt(x0, y1))
        return top + (y - y0) * (bottom - top)
    }

    // Whether a position is on the outer edge of the grid
    private fun Terrain.isOnBorder(point: Pair<Float, Float>): Boolean {
        val (x, y) = point
        return x == 0f || y == 0f || x == width - 1f || y == height - 1f
    }

    @Test
    fun `every contour point is at the contour elevation`() {
        checkThat(anyTerrain()).satisfies { terrain ->
            terrain.contours().flatten().all {
                Arithmetic.isApproximatelyEqual(terrain.interpolate(it), terrain.threshold, tolerance = 0.001f)
            }
        }
    }

    @Test
    fun `contours either form a loop or run from one border to another`() {
        checkThat(anyTerrain()).satisfies { terrain ->
            terrain.contours().all { line ->
                val isLoop = line.first() == line.last()
                isLoop || terrain.isOnBorder(line.first()) && terrain.isOnBorder(line.last())
            }
        }
    }
}

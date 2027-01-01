package com.kylecorry.trail_sense.shared.dem

import com.kylecorry.andromeda.bitmaps.FloatBitmap
import com.kylecorry.sol.math.Vector2
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class DEMExtensionsTest {

    @ParameterizedTest
    @ValueSource(ints = [2, 4, 32])
    fun `slope is the same on a finer grid`(scale: Int) {
        fun gradient(step: Int): Vector2 {
            val width = 2 * step + 1
            val grid = FloatBitmap(width, width, 1)
            for (i in grid.data.indices) {
                val x = 4 + (i % width).toFloat() / step
                val y = 6 + (i / width).toFloat() / step
                grid.data[i] = getElevation(x * 30f, y * 40f)
            }
            return TerrainGradients(grid, 30.0 / step, 40.0 / step, step).sample(step, step, ::Vector2)
        }

        val expected = gradient(1)
        val actual = gradient(scale)
        assertEquals(expected.x, actual.x, 0.0001f)
        assertEquals(expected.y, actual.y, 0.0001f)
    }

    @ParameterizedTest
    @ValueSource(ints = [1, 2, 4, 32])
    fun `matches individual gradients with water mask`(distance: Int) {
        val grid = FloatBitmap(2 * distance + 8, 2 * distance + 5, 2)
        for (i in grid.data.indices) {
            grid.data[i] = (i * 71 % 109 - 50) * 2.3f
        }
        val gradients = TerrainGradients(grid, 30.0, 40.0, distance)
        assertTrue(gradients.matches(30.0, 40.0, distance))
        assertFalse(gradients.matches(31.0, 40.0, distance))
        assertFalse(gradients.matches(30.0, 40.0, distance + 1))
        for (y in distance until grid.height - distance) {
            for (x in distance until grid.width - distance) {
                val expected = getSlopeVector(30.0, 40.0, x, y, { a, b -> grid.get(a, b, 0) }, distance)
                gradients.sample(x, y) { dx, dy ->
                    assertEquals(expected.x, dx)
                    assertEquals(expected.y, dy)
                }
            }
        }
    }

    private fun getElevation(x: Float, y: Float): Float {
        return x * x / 500f + y * y * y / 100000f
    }
}

private fun getSlopeVector(
    cellSizeX: Double,
    cellSizeY: Double,
    x: Int,
    y: Int,
    getElevation: (Int, Int) -> Float,
    neighborDistance: Int = 1
): Vector2 {
    val west = x - neighborDistance
    val east = x + neighborDistance
    val south = y - neighborDistance
    val north = y + neighborDistance
    val a = getElevation(west, south)
    val b = getElevation(x, south)
    val c = getElevation(east, south)
    val d = getElevation(west, y)
    val f = getElevation(east, y)
    val g = getElevation(west, north)
    val h = getElevation(x, north)
    val i = getElevation(east, north)

    val dx = (((c + 2 * f + i) - (a + 2 * d + g)) / (8 * neighborDistance * cellSizeX)).toFloat()
    val dy = (((g + 2 * h + i) - (a + 2 * b + c)) / (8 * neighborDistance * cellSizeY)).toFloat()
    return Vector2(dx, dy)
}

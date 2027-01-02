package com.kylecorry.trail_sense.shared.dem

import com.kylecorry.andromeda.bitmaps.FloatBitmap
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.math.sqrt

class ElevationSamplerTest {
    @ParameterizedTest
    @ValueSource(ints = [1, 2, 8, 32])
    fun `ruggedness uses each neighbor and skips the water mask`(distance: Int) {
        for (channels in 1..2) {
            val grid = FloatBitmap(2 * distance + 4, 2 * distance + 3, channels)
            for (index in grid.data.indices) {
                grid.data[index] = (index * 13 % 317) * 1.2f
            }
            val elevations = ElevationSampler(grid, distance)
            val x = distance + 3
            val y = distance + 1
            val center = grid.get(x, y, 0)
            assertEquals(center, elevations(x, y))
            var sum = 0f
            for (dy in -1..1) {
                for (dx in -1..1) {
                    if (dx == 0 && dy == 0) continue
                    val value = grid.get(x + dx * distance, y + dy * distance, 0)
                    val spacing = when {
                        dx == 0 -> 40.0
                        dy == 0 -> 30.0
                        else -> 35.5
                    }
                    val diff = ((value - center) / (spacing * distance)).toFloat()
                    sum += diff * diff
                }
            }
            assertEquals(sqrt(sum), elevations.ruggedness(x, y, 30.0 * distance, 40.0 * distance, 35.5 * distance))
        }
    }
}

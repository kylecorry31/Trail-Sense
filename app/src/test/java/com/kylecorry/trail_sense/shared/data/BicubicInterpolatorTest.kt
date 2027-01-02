package com.kylecorry.trail_sense.shared.data

import com.kylecorry.andromeda.bitmaps.FloatBitmap
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class BicubicInterpolatorTest {

    @ParameterizedTest
    @ValueSource(ints = [1, 2, 4])
    fun `matches independent samples across reused and skipped rows`(channels: Int) {
        val source = FloatBitmap(12, 14, channels)
        for (i in source.data.indices) {
            source.data[i] = (i * 47 % 97 - 32) * 0.13f
        }
        val xs = floatArrayOf(11f, 11.125f, 12.333f, 19.99f)
        val ys = floatArrayOf(31.8f, 30.5f, 30.25f, 29f, 23.7f, 21f, 25.1f)
        val output = FloatBitmap(xs.size, ys.size, channels)
        val expected = FloatArray(output.data.size)
        val interpolator = BicubicInterpolator()
        var offset = 0
        for (y in ys) {
            for (x in xs) {
                assertTrue(interpolator.interpolate(source, x - 10, y - 20, expected, offset))
                offset += channels
            }
        }
        assertTrue(interpolator.interpolateGrid(source, xs, ys, 10, 20, output))
        assertArrayEquals(expected, output.data)
    }

    @Test
    fun `falls back at edges and missing samples`() {
        val source = FloatBitmap(8, 8, 2)
        val output = FloatBitmap(2, 2, 2)
        fun sample(x: Float, y: Float) = BicubicInterpolator().interpolateGrid(
            source, floatArrayOf(1f, x), floatArrayOf(1f, y), 0, 0, output
        )
        assertFalse(sample(0.5f, 2f))
        assertFalse(sample(2f, 6f))
        assertTrue(sample(4f, 4f))
        source.data[(5 * 8 + 5) * 2 + 1] = Float.NaN
        assertFalse(sample(4f, 4f))
    }
}

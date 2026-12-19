package com.kylecorry.trail_sense.shared.data

import android.graphics.Bitmap
import android.graphics.Rect
import android.util.Size
import com.kylecorry.andromeda.bitmaps.FloatBitmap
import com.kylecorry.sol.science.geology.CoordinateBounds
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class GeographicImageGridTest {

    @Test
    fun readsInteriorWithoutLookingUpNeighbors() = runBlocking {
        val output = FloatBitmap(2, 2, 1)
        source(0).read(doubleArrayOf(3.5, 4.5), doubleArrayOf(3.25, 4.75), output) {
            error("Interior samples should not need neighbors")
        }
        assertArrayEquals(floatArrayOf(3.25f, 4.75f, 3.25f, 4.75f), output.data, 0.0001f)
    }

    @Test
    fun interpolatesAcrossTheSeamWithoutOverwritingOutsideColumns() = runBlocking {
        val west = source(0)
        val east = source(8)
        val latitudes = doubleArrayOf(3.5, 4.5)
        val longitudes = doubleArrayOf(7.25, 7.75, 8.25, 8.75)
        val output = FloatBitmap(4, 2, 1)
        var requests = 0
        west.read(latitudes, longitudes, output) {
            requests++
            listOf(east)
        }
        east.read(latitudes, longitudes, output) {
            requests++
            listOf(west)
        }

        assertEquals(2, requests)
        assertArrayEquals(FloatArray(8) { longitudes[it % 4].toFloat() }, output.data, 0.0001f)
    }

    private fun source(west: Int): GeographicImageSource {
        val reader = object : DataImageReader {
            override val channels = 1
            override fun getSize() = Size(8, 8)

            override suspend fun getRegion(rect: Rect, config: Bitmap.Config): Pair<FloatBitmap, Boolean> {
                val grid = FloatBitmap(rect.width(), rect.height(), channels)
                for (index in grid.data.indices) {
                    grid.data[index] = west + rect.left + index % grid.width + 0.5f
                }
                return grid to true
            }
        }
        return GeographicImageSource(
            reader,
            bounds = CoordinateBounds(8.0, west + 8.0, 0.0, west.toDouble()),
            valuePixelOffset = 0.5f,
            interpolationOrder = 2
        )
    }
}

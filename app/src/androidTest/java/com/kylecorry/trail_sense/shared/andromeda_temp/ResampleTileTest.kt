package com.kylecorry.trail_sense.shared.andromeda_temp

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Size
import com.kylecorry.sol.science.geology.CoordinateBounds
import org.junit.Assert.assertEquals
import org.junit.Test

class ResampleTileTest {

    @Test
    fun keepsPixelsAtTheirLocation() {
        val degrees = 8
        val redPerDegree = 20
        val bluePerDegree = 25
        val pixels = IntArray(degrees * degrees) {
            val longitude = it % degrees + 0.5f
            val latitude = degrees - it / degrees - 0.5f
            Color.rgb((longitude * redPerDegree).toInt(), 0, (latitude * bluePerDegree).toInt())
        }
        val image = Bitmap.createBitmap(pixels, degrees, degrees, Bitmap.Config.ARGB_8888)
        val north = 5.63
        val west = 2.29
        val tileDegrees = 3.17

        listOf(64, 128).forEach { size ->
            val tile = ResampleTile(
                CoordinateBounds(degrees.toDouble(), degrees.toDouble(), 0.0, 0.0),
                CoordinateBounds(north, west + tileDegrees, north - tileDegrees, west),
                Size(size, size)
            ).execute(image)

            assertEquals(size, tile.width)
            assertEquals(size, tile.height)
            listOf(0, size / 3, size - 1).forEach { pixel ->
                val offset = (pixel + 0.5) / size * tileDegrees
                val color = tile.getPixel(pixel, pixel)
                assertEquals((west + offset) * redPerDegree, Color.red(color).toDouble(), 1.5)
                assertEquals((north - offset) * bluePerDegree, Color.blue(color).toDouble(), 1.5)
            }
        }
    }
}

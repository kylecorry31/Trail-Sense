package com.kylecorry.trail_sense.shared.map_layers.tiles

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.tiles.TileSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.Instant

class TileLoaderTest {
    @Test
    fun polarTilesAcrossTheDateLineStayInTheLastRow() {
        val tiles = TileMath.getTiles(CoordinateBounds(-88.0, -179.0, -90.0, 179.0), 4)
        assertEquals(setOf(Tile(15, 15, 4), Tile(0, 15, 4)), tiles.toSet())
    }

    @Test
    fun worldEdgesStayWithinTheTileGrid() {
        assertEquals(Tile(0, 0, 20), TileMath.getTile(90.0, -180.0, 20))
        val last = (1 shl 20) - 1
        assertEquals(Tile(last, last, 20), TileMath.getTile(-90.0, 180.0, 20))
        val wrapped = CoordinateBounds(1.0, -179.0, -1.0, 179.0)
        assertEquals(listOf(Tile(0, 0, 0)), TileMath.getTiles(wrapped, 0))
    }

    @Test
    fun updatesBothSidesAndCornersAndReloadsAfterInvalidation() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val center = Tile(3, 3, 4)
        val right = center.getNeighbor(1, 0)
        val diagonal = center.getNeighbor(1, 1)
        val colors = mutableMapOf(center to Color.RED, right to Color.BLUE, diagonal to Color.GREEN)
        val source = object : TileSource {
            override suspend fun loadTile(context: Context, tile: Tile, params: Bundle): Bitmap {
                return Bitmap.createBitmap(8, 8, Bitmap.Config.RGB_565).apply {
                    eraseColor(colors.getValue(tile))
                }
            }
        }
        val queue = TileQueue()
        val loader = TileLoader(source, queue, padding = 2, tag = "border-test")
        val prefs = Bundle()
        val tiles = colors.keys.toList()
        queue.setDesiredTiles(tiles)
        fun frame() = loader.loadTiles(tiles, Instant.EPOCH, prefs, context = context)
        try {
            val images = frame()
            queue.load(1)
            assertSame(images, frame())
            assertEquals(0, queue.count())
            images.first().withImage {
                assertEquals(Color.RED, it!!.getPixel(0, 4))
                assertEquals(Color.BLUE, it.getPixel(11, 4))
                assertEquals(Color.GREEN, it.getPixel(10, 10))
            }
            images[1].withImage { assertEquals(Color.RED, it!!.getPixel(0, 4)) }
            images[2].withImage { assertEquals(Color.RED, it!!.getPixel(1, 1)) }

            colors[right] = Color.YELLOW
            loader.invalidateCache()
            frame()
            queue.load(1)
            images.first().withImage { assertEquals(Color.YELLOW, it!!.getPixel(10, 5)) }
        } finally {
            loader.clearCache()
        }
    }
}

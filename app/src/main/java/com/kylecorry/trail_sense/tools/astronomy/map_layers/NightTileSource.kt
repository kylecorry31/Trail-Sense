package com.kylecorry.trail_sense.tools.astronomy.map_layers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.sol.math.MathExtensions.toDegrees
import com.kylecorry.sol.math.Vector3Precise
import com.kylecorry.sol.math.trigonometry.Trigonometry.cosDegrees
import com.kylecorry.sol.math.trigonometry.Trigonometry.sinDegrees
import com.kylecorry.sol.science.astronomy.Astronomy
import com.kylecorry.sol.science.astronomy.units.ObserverLatitude
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.trail_sense.shared.map_layers.tiles.Tile
import com.kylecorry.trail_sense.shared.map_layers.tiles.TilePixelGrid
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.MapLayerParams
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.getPreferences
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.tiles.TileSource
import java.time.Instant
import kotlin.math.asin

class NightTileSource : TileSource {

    override suspend fun loadTile(context: Context, tile: Tile, params: Bundle): Bitmap? = onDefault {
        val smooth = params.getPreferences().getBoolean(SMOOTH, DEFAULT_SMOOTH)
        val time = Instant.ofEpochMilli(params.getLong(MapLayerParams.PARAM_TIME)).toZonedDateTime()
        val sun = Astronomy.getSunECEF(time)

        when (val alpha = getUniformAlpha(tile, sun, smooth)) {
            null -> render(tile, sun, smooth)
            0 -> null
            else -> Bitmap.createBitmap(tile.size.width, tile.size.height, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.argb(alpha, 0, 0, 0))
            }
        }
    }

    /**
     * @return the alpha of every pixel in the tile, or null if the alpha may vary
     */
    private fun getUniformAlpha(tile: Tile, sun: Vector3Precise, smooth: Boolean): Int? {
        val center = tile.getCenter()
        val sinAltitude = ObserverLatitude(center.latitude).getSinAltitude(
            sun,
            sinDegrees(center.longitude),
            cosDegrees(center.longitude)
        )
        val altitude = asin(sinAltitude.coerceIn(-1.0, 1.0)).toDegrees()
        // WHY: The sun's altitude changes by at most the angular distance travelled
        val maxChange = TilePixelGrid.getMaxDegreesFromCenter(tile)
        val pixelAngle = TilePixelGrid.getPixelAngle(tile)
        val lightest = getAlpha(sinDegrees((altitude + maxChange).coerceAtMost(90.0)), pixelAngle, smooth)
        val darkest = getAlpha(sinDegrees((altitude - maxChange).coerceAtLeast(-90.0)), pixelAngle, smooth)
        return lightest.takeIf { it == darkest }
    }

    private fun render(tile: Tile, sun: Vector3Precise, smooth: Boolean): Bitmap {
        val grid = TilePixelGrid(tile)
        val pixels = IntArray(grid.width * grid.height)
        var index = 0
        for (row in 0 until grid.height) {
            val observer = ObserverLatitude(grid.sinLatitudes[row], grid.cosLatitudes[row])
            val pixelAngle = grid.pixelAngle * observer.cosLatitude
            for (column in 0 until grid.width) {
                val sinAltitude = observer.getSinAltitude(sun, grid.sinLongitudes[column], grid.cosLongitudes[column])
                pixels[index++] = Color.argb(getAlpha(sinAltitude, pixelAngle, smooth), 0, 0, 0)
            }
        }
        return Bitmap.createBitmap(pixels, grid.width, grid.height, Bitmap.Config.ARGB_8888)
    }

    private fun getAlpha(sinAltitude: Double, pixelAngle: Double, smooth: Boolean): Int {
        return if (smooth) {
            NightShading.getSmoothAlpha(sinAltitude)
        } else {
            NightShading.getBandedAlpha(sinAltitude, pixelAngle)
        }
    }

    companion object {
        const val SOURCE_ID = "night"
        const val SMOOTH = "smooth"
        const val DEFAULT_SMOOTH = false
    }

}

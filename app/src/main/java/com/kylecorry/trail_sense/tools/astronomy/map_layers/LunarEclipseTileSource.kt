package com.kylecorry.trail_sense.tools.astronomy.map_layers

import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import androidx.core.graphics.alpha
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.andromeda.core.ui.colormaps.AlphaColorMap
import com.kylecorry.luna.cache.MemoryLRUCache
import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.sol.math.MathExtensions.toRadians
import com.kylecorry.sol.math.Vector3Precise
import com.kylecorry.sol.math.arithmetic.Arithmetic
import com.kylecorry.sol.math.trigonometry.Trigonometry.cosDegrees
import com.kylecorry.sol.math.trigonometry.Trigonometry.sinDegrees
import com.kylecorry.sol.science.astronomy.Astronomy
import com.kylecorry.sol.science.astronomy.units.ObserverLatitude
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.trail_sense.shared.colors.AppColor
import com.kylecorry.trail_sense.shared.map_layers.tiles.Tile
import com.kylecorry.trail_sense.shared.map_layers.tiles.TilePixelGrid
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.MapLayerParams
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.getPreferences
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.tiles.TileSource
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyService
import com.kylecorry.trail_sense.tools.astronomy.domain.LunarEclipseWindow
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import kotlin.math.roundToInt

class LunarEclipseTileSource : TileSource {

    private val colorMap = AlphaColorMap(AppColor.Orange.color, 200)
    private val astronomy = AstronomyService()
    private val eclipseCache = MemoryLRUCache<EclipseKey, LunarEclipseWindow?>(1)

    override suspend fun loadTile(context: Context, tile: Tile, params: Bundle): Bitmap? = onDefault {
        val showPath = params.getPreferences().getBoolean(SHOW_PATH, DEFAULT_SHOW_PATH)
        val time = Instant.ofEpochMilli(params.getLong(MapLayerParams.PARAM_TIME)).toZonedDateTime()
        val eclipse = eclipseCache.getOrPut(EclipseKey(time, showPath)) {
            getEclipse(time, if (showPath) PATH_BUFFER else Duration.ZERO)
        } ?: return@onDefault null

        render(tile, eclipse)
    }

    private fun render(tile: Tile, eclipse: LunarEclipseWindow): Bitmap? {
        val start = Astronomy.getMoonECEF(eclipse.start)
        val end = if (eclipse.end == eclipse.start) start else Astronomy.getMoonECEF(eclipse.end)
        val color = colorMap.getColor(eclipse.obscuration)
        val center = tile.getCenter()
        val centerAngle = getAngleAboveHorizon(
            start,
            end,
            ObserverLatitude(center.latitude),
            sinDegrees(center.longitude),
            cosDegrees(center.longitude)
        )
        // WHY: The altitude changes by at most the angular distance travelled, plus up to 2% for the moon's parallax. The extra degree covers blended edges.
        val maxChange = (1.02 * TilePixelGrid.getMaxDegreesFromCenter(tile) + 1).toRadians()
        if (centerAngle < -maxChange) {
            return null
        }
        if (centerAngle > maxChange) {
            return Bitmap.createBitmap(tile.size.width, tile.size.height, Bitmap.Config.ARGB_8888).apply {
                eraseColor(color)
            }
        }

        val grid = TilePixelGrid(tile)
        val pixels = IntArray(grid.width * grid.height)
        var isVisible = false
        var index = 0
        for (row in 0 until grid.height) {
            val observer = ObserverLatitude(grid.sinLatitudes[row], grid.cosLatitudes[row])
            val pixelAngle = grid.pixelAngle * observer.cosLatitude
            for (column in 0 until grid.width) {
                val sinLongitude = grid.sinLongitudes[column]
                val cosLongitude = grid.cosLongitudes[column]
                val angle = getAngleAboveHorizon(start, end, observer, sinLongitude, cosLongitude)
                val coverage = (angle / pixelAngle + 0.5).coerceIn(0.0, 1.0)
                if (coverage > 0) {
                    isVisible = true
                }
                pixels[index++] = color.withAlpha((color.alpha * coverage).roundToInt())
            }
        }
        if (!isVisible) {
            return null
        }
        return Bitmap.createBitmap(pixels, grid.width, grid.height, Bitmap.Config.ARGB_8888)
    }

    /**
     * @return the angle the moon is above the horizon at the start or end, whichever is higher, in radians. This is
     * only accurate near the horizon.
     */
    private fun getAngleAboveHorizon(
        start: Vector3Precise,
        end: Vector3Precise,
        observer: ObserverLatitude,
        sinLongitude: Double,
        cosLongitude: Double
    ): Double {
        var sinAltitude = observer.getSinAltitude(start, sinLongitude, cosLongitude)
        if (end !== start) {
            sinAltitude = maxOf(sinAltitude, observer.getSinAltitude(end, sinLongitude, cosLongitude))
        }
        return sinAltitude - ObserverLatitude.SIN_REFRACTED_HORIZON
    }

    /**
     * Gets the part of an eclipse which is within [buffer] of the time.
     */
    private fun getEclipse(time: ZonedDateTime, buffer: Duration): LunarEclipseWindow? {
        val eclipse = astronomy.getNextLunarEclipseWindow(time.minus(buffer)) ?: return null
        val start = maxOf(eclipse.start, time.minus(buffer))
        val end = minOf(eclipse.end, time.plus(buffer))
        if (start > end || Arithmetic.isZero(eclipse.obscuration)) {
            return null
        }
        return eclipse.copy(start = start, end = end)
    }

    private data class EclipseKey(val time: ZonedDateTime, val showPath: Boolean)

    companion object {
        const val SOURCE_ID = "lunar_eclipse"
        const val SHOW_PATH = "show_path"
        const val DEFAULT_SHOW_PATH = false
        private val PATH_BUFFER = Duration.ofHours(8)
    }

}

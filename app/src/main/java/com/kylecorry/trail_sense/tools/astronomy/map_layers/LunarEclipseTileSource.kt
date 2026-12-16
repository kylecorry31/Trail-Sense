package com.kylecorry.trail_sense.tools.astronomy.map_layers

import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import com.kylecorry.andromeda.core.ui.colormaps.AlphaColorMap
import com.kylecorry.luna.cache.MemoryLRUCache
import com.kylecorry.sol.math.arithmetic.Arithmetic
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.colors.AppColor
import com.kylecorry.trail_sense.shared.map_layers.tiles.ParallelCoordinateGridValueProvider
import com.kylecorry.trail_sense.shared.map_layers.tiles.Tile
import com.kylecorry.trail_sense.shared.map_layers.tiles.TileImageUtils
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.MapLayerParams
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.getPreferences
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.tiles.TileSource
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyService
import com.kylecorry.trail_sense.tools.astronomy.domain.LunarEclipseWindow
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime

class LunarEclipseTileSource : TileSource {

    private val colorMap = AlphaColorMap(AppColor.Orange.color, 200)
    private val astronomy = AstronomyService()
    private val eclipseCache = MemoryLRUCache<EclipseKey, LunarEclipseWindow?>(1)

    override suspend fun loadTile(context: Context, tile: Tile, params: Bundle): Bitmap? {
        val preferences = params.getPreferences()
        val showPath = preferences.getBoolean(SHOW_PATH, DEFAULT_SHOW_PATH)

        val time = Instant.ofEpochMilli(params.getLong(MapLayerParams.PARAM_TIME))
            .toZonedDateTime()
        val bounds = tile.getBounds()

        val eclipse = eclipseCache.getOrPut(EclipseKey(time, showPath)) {
            getEclipse(time, if (showPath) PATH_BUFFER else Duration.ZERO)
        } ?: return null

        val isEclipseVisible = arrayOf(
            bounds.northWest,
            bounds.southWest,
            bounds.center,
            bounds.northEast,
            bounds.southEast
        ).any { isVisible(eclipse, it) }

        if (!isEclipseVisible) {
            return null
        }

        val resolution = TileImageUtils.getRequiredResolution(tile, 8)
        return TileImageUtils.getSampledImage(
            tile.getBounds(),
            resolution,
            tile.size,
            Bitmap.Config.ARGB_8888,
            padding = 2,
            smoothPixelEdges = true,
            valueProvider = ParallelCoordinateGridValueProvider { lat, lon ->
                if (isVisible(eclipse, Coordinate(lat, lon))) eclipse.obscuration else 0f
            }
        ) { x, y, getValue ->
            val value = getValue(x, y)
            colorMap.getColor(value)
        }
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

    private fun isVisible(eclipse: LunarEclipseWindow, location: Coordinate): Boolean {
        return astronomy.isMoonUp(location, eclipse.start) ||
                (eclipse.end != eclipse.start && astronomy.isMoonUp(location, eclipse.end))
    }

    private data class EclipseKey(val time: ZonedDateTime, val showPath: Boolean)

    companion object {
        const val SOURCE_ID = "lunar_eclipse"
        const val SHOW_PATH = "show_path"
        const val DEFAULT_SHOW_PATH = false
        private val PATH_BUFFER = Duration.ofHours(8)
    }

}

package com.kylecorry.trail_sense.tools.astronomy.map_layers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import com.kylecorry.luna.cache.MemoryLRUCache
import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.sol.math.MathExtensions.toRadians
import com.kylecorry.sol.math.trigonometry.Trigonometry.cosDegrees
import com.kylecorry.sol.math.trigonometry.Trigonometry.sinDegrees
import com.kylecorry.sol.science.astronomy.eclipse.solar.SolarEclipseObserver
import com.kylecorry.sol.science.astronomy.eclipse.solar.SolarEclipseTrack
import com.kylecorry.sol.science.astronomy.units.ObserverLatitude
import com.kylecorry.sol.time.Time.atStartOfDay
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.trail_sense.shared.map_layers.tiles.Tile
import com.kylecorry.trail_sense.shared.map_layers.tiles.TilePixelGrid
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.MapLayerParams
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.getPreferences
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.tiles.TileSource
import java.time.Instant
import java.time.ZonedDateTime
import kotlin.math.roundToInt
import kotlin.math.sqrt

class SolarEclipseTileSource : TileSource {

    private val trackCache = MemoryLRUCache<TrackKey, SolarEclipseTrack?>(1)

    override suspend fun loadTile(context: Context, tile: Tile, params: Bundle): Bitmap? = onDefault {
        val preferences = params.getPreferences()
        val smooth = preferences.getBoolean(SMOOTH, DEFAULT_SMOOTH)
        val showPath = preferences.getBoolean(SHOW_PATH, DEFAULT_SHOW_PATH)
        val time = Instant.ofEpochMilli(params.getLong(MapLayerParams.PARAM_TIME)).toZonedDateTime()

        val key = TrackKey(if (showPath) time.atStartOfDay() else time, showPath)
        val track = trackCache.getOrPut(key) {
            if (showPath) SolarEclipseTrack.between(key.time, key.time.plusDays(1)) else SolarEclipseTrack.at(key.time)
        } ?: return@onDefault null

        if (mayBeInShadow(tile, track)) render(tile, track, smooth, showPath) else null
    }

    private fun mayBeInShadow(tile: Tile, track: SolarEclipseTrack): Boolean {
        val center = tile.getCenter()
        val observer = SolarEclipseObserver(track)
        observer.moveTo(
            ObserverLatitude(center.latitude),
            sinDegrees(center.longitude),
            cosDegrees(center.longitude)
        )
        val maxGroundAngle = TilePixelGrid.getMaxDegreesFromCenter(tile).toRadians()
        // WHY: Moving an Earth radius shifts the moon by at most one over its distance, which is always over 54 Earth radii
        return observer.getSmallestSeparation() - maxGroundAngle / 54 <= MAX_CONTACT_ANGLE
    }

    private fun render(tile: Tile, track: SolarEclipseTrack, smooth: Boolean, showPath: Boolean): Bitmap? {
        val spacing = getSampleSpacing(tile)
        val grid = TilePixelGrid(tile, extra = spacing + 1)
        val observer = SolarEclipseObserver(track)
        val obscurations = SampledPixels(tile.size.width, tile.size.height, spacing)
        val sunHeights = SampledPixels(tile.size.width, tile.size.height, spacing)
        for (row in 0 until grid.height step spacing) {
            val latitude = ObserverLatitude(grid.sinLatitudes[row], grid.cosLatitudes[row])
            for (column in 0 until grid.width step spacing) {
                observer.moveTo(latitude, grid.sinLongitudes[column], grid.cosLongitudes[column])
                if (showPath) {
                    obscurations.set(column, row, observer.getPeakObscuration())
                } else {
                    obscurations.set(column, row, observer.getObscuration())
                    sunHeights.set(column, row, observer.sunAboveHorizon)
                }
            }
        }
        return shade(tile, grid, obscurations, if (showPath) null else sunHeights, smooth)
    }

    /**
     * @param sunHeights the angles of the sun above the horizon, or null if the obscurations already account for it
     */
    private fun shade(
        tile: Tile,
        grid: TilePixelGrid,
        obscurations: SampledPixels,
        sunHeights: SampledPixels?,
        smooth: Boolean
    ): Bitmap? {
        val width = tile.size.width
        val height = tile.size.height
        val pixels = IntArray(width * height)
        var isVisible = false
        for (row in 0 until height) {
            val pixelAngle = grid.pixelAngle * grid.cosLatitudes[row]
            for (column in 0 until width) {
                val obscuration = obscurations.get(column, row)
                if (obscuration <= 0) {
                    continue
                }
                var alpha = if (smooth) {
                    SolarEclipseShading.getSmoothAlpha(obscuration)
                } else {
                    val dx = obscurations.get(column + 1, row) - obscuration
                    val dy = obscurations.get(column, row + 1) - obscuration
                    SolarEclipseShading.getBandedAlpha(obscuration, sqrt(dx * dx + dy * dy))
                }
                if (sunHeights != null) {
                    val daylight = (sunHeights.get(column, row) / pixelAngle + 0.5).coerceIn(0.0, 1.0)
                    alpha = (alpha * daylight).roundToInt()
                }
                if (alpha > 0) {
                    isVisible = true
                }
                pixels[row * width + column] = Color.argb(alpha, 0, 0, 0)
            }
        }
        return if (isVisible) Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888) else null
    }

    private fun getSampleSpacing(tile: Tile): Int {
        val pixelAngle = TilePixelGrid.getPixelAngle(tile)
        return SAMPLE_SPACINGS.firstOrNull { it * pixelAngle <= MAX_SAMPLE_ANGLE } ?: 1
    }

    private data class TrackKey(val time: ZonedDateTime, val showPath: Boolean)

    companion object {
        const val SOURCE_ID = "solar_eclipse"
        const val SMOOTH = "smooth"
        const val SHOW_PATH = "show_path"
        const val DEFAULT_SMOOTH = false
        const val DEFAULT_SHOW_PATH = false

        private val SAMPLE_SPACINGS = listOf(8, 4, 2)

        /** About 20 km, over which the obscuration changes linearly enough that filling in between isn't visible */
        private const val MAX_SAMPLE_ANGLE = 0.0031

        /** More than the radii of the sun and moon put together, in radians */
        private val MAX_CONTACT_ANGLE = 0.57.toRadians()
    }
}

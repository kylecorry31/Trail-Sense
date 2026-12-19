package com.kylecorry.trail_sense.shared.dem.map_layers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import com.kylecorry.andromeda.bitmaps.operations.Conditional
import com.kylecorry.andromeda.bitmaps.operations.ReplaceColor
import com.kylecorry.andromeda.bitmaps.operations.applyOperations
import com.kylecorry.sol.math.MathExtensions.toDegrees
import com.kylecorry.trail_sense.shared.dem.DEM
import com.kylecorry.trail_sense.shared.dem.SlopeGrid
import com.kylecorry.trail_sense.shared.dem.SlopeThreshold
import com.kylecorry.trail_sense.shared.dem.colors.SlopeColorMapFactory
import com.kylecorry.trail_sense.shared.dem.colors.SlopeColorStrategy
import com.kylecorry.trail_sense.shared.dem.getElevationTileSize
import com.kylecorry.trail_sense.shared.dem.getSlopeAngle
import com.kylecorry.trail_sense.shared.map_layers.tiles.Tile
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.getPreferences
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.tiles.TileSource
import com.kylecorry.trail_sense.shared.withId
import kotlin.math.absoluteValue

class SlopeMapTileSource : TileSource {

    private val colors = SlopeColorStrategy.entries.associateWith {
        lazy { SlopeColorMapFactory().getSlopeColorMap(it) }
    }

    override suspend fun loadTile(context: Context, tile: Tile, params: Bundle): Bitmap? {
        val preferences = params.getPreferences()
        val strategyId = preferences.getString(COLOR)?.toLongOrNull()
        val colorMap = colors.getValue(
            SlopeColorStrategy.entries.withId(strategyId ?: 0) ?: DEFAULT_COLOR
        ).value
        val smooth = preferences.getBoolean(SMOOTH, DEFAULT_SMOOTH)
        val hideFlatGround =
            preferences.getBoolean(
                HIDE_FLAT_GROUND,
                DEFAULT_HIDE_FLAT_GROUND
            )

        val zoomLevel = tile.z.coerceIn(DEM.IMAGE_MIN_ZOOM_LEVEL, DEM.IMAGE_MAX_ZOOM_LEVEL)
        val bounds = tile.getBounds()

        val grid = SlopeGrid.fromZoomLevel(zoomLevel) ?: return null
        val resolution = grid.resolution

        val flatColor = colorMap.getSlopeColor(0f)

        val bands = if (smooth) null else intArrayOf(
            flatColor,
            colorMap.getSlopeColor(10f),
            colorMap.getSlopeColor(20f),
            colorMap.getSlopeColor(30f),
            colorMap.getSlopeColor(45f)
        )

        return DEM.getSlopeImage(
            bounds,
            grid,
            if (hideFlatGround) tile.size else getElevationTileSize(resolution, bounds),
            flatColor
        ) { dx, dy ->
            val magnitudeSquared = dx * dx + dy * dy
            when {
                bands != null -> bands[slopeBand(dx, dy, magnitudeSquared)]
                FLAT_LIMIT.compare(dx, dy, magnitudeSquared) < 0 -> flatColor
                else -> {
                    val degrees = getSlopeAngle(dx, dy).toDegrees().absoluteValue
                    if (hideFlatGround && degrees <= 10f) flatColor else colorMap.getSlopeColor(degrees)
                }
            }
        }.applyOperations(
            Conditional(
                hideFlatGround,
                ReplaceColor(
                    flatColor,
                    Color.TRANSPARENT,
                    80f,
                    interpolate = false,
                    inPlace = true
                )
            )
        ).apply {
            setHasAlpha(hideFlatGround)
        }
    }

    companion object {
        private val FLAT_LIMIT = SlopeThreshold(5f)
        private val BAND_LIMITS = arrayOf(SlopeThreshold(10f), SlopeThreshold(20f), SlopeThreshold(30f), SlopeThreshold(45f))

        internal fun slopeBand(dx: Float, dy: Float, magnitudeSquared: Float): Int {
            for (i in BAND_LIMITS.indices) {
                if (BAND_LIMITS[i].compare(dx, dy, magnitudeSquared) <= 0) return i
            }
            return BAND_LIMITS.size
        }

        const val SOURCE_ID = "slope"
        const val COLOR = "color"
        const val SMOOTH = "smooth"
        const val HIDE_FLAT_GROUND = "hide_flat_ground"
        val DEFAULT_COLOR = SlopeColorStrategy.GreenToRed
        const val DEFAULT_SMOOTH = true
        const val DEFAULT_HIDE_FLAT_GROUND = false
    }

}

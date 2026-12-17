package com.kylecorry.trail_sense.shared.dem.map_layers

import android.content.Context

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import com.kylecorry.trail_sense.shared.dem.DEM
import com.kylecorry.trail_sense.shared.dem.SlopeGrid
import com.kylecorry.trail_sense.shared.dem.colors.RuggednessDefaultColorMap
import com.kylecorry.trail_sense.shared.dem.getCellSizeX
import com.kylecorry.trail_sense.shared.dem.getCellSizeY
import com.kylecorry.trail_sense.shared.dem.getElevationTileSize
import com.kylecorry.trail_sense.shared.map_layers.tiles.Tile
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.getPreferences
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.tiles.TileSource
import kotlin.math.hypot
import kotlin.math.sqrt

class RuggednessMapTileSource : TileSource {

    override suspend fun loadTile(context: Context, tile: Tile, params: Bundle): Bitmap? {
        val preferences = params.getPreferences()
        val highResolution =
            preferences.getBoolean(
                HIGH_RESOLUTION,
                DEFAULT_HIGH_RESOLUTION
            )
        val colorMap = RuggednessDefaultColorMap()

        val zoomLevel = tile.z.coerceIn(DEM.IMAGE_MIN_ZOOM_LEVEL, DEM.IMAGE_MAX_ZOOM_LEVEL)
        val bounds = tile.getBounds()

        val grid = SlopeGrid.fromZoomLevel(zoomLevel, highResolution) ?: return null
        val resolution = grid.resolution

        val cellSizeX = getCellSizeX(resolution, bounds)
        val cellSizeY = getCellSizeY(resolution)
        val diagonalCellSize = hypot(cellSizeX, cellSizeY) / sqrt(2.0)
        val neighborDistance = grid.neighborDistance

        val padding = 2
        return DEM.getElevationImage(
            bounds,
            resolution,
            getElevationTileSize(resolution, bounds),
            config = Bitmap.Config.ARGB_8888,
            padding = padding,
            neighborDistance = grid.neighborDistance,
            oceanColor = colorMap.getRuggednessColor(0f),
            inlandWaterColor = colorMap.getRuggednessColor(0f)
        ) { x, y, getElevation ->
            val center = getElevation(x, y)
            var sum = 0f

            for (dy in -1..1) {
                for (dx in -1..1) {
                    if (dx == 0 && dy == 0) {
                        continue
                    }
                    val cellSize = when {
                        dy == 0 -> cellSizeX
                        dx == 0 -> cellSizeY
                        else -> diagonalCellSize
                    }
                    val neighbor = getElevation(x + dx * neighborDistance, y + dy * neighborDistance)
                    val diff = ((neighbor - center) / (cellSize * neighborDistance)).toFloat()
                    sum += diff * diff
                }
            }

            val ruggedness = sqrt(sum)
            colorMap.getRuggednessColor(ruggedness)
        }.apply {
            setHasAlpha(false)
        }
    }

    companion object {
        const val SOURCE_ID = "ruggedness"
        const val HIGH_RESOLUTION = "high_resolution"
        const val DEFAULT_HIGH_RESOLUTION = false
    }
}

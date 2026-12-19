package com.kylecorry.trail_sense.shared.dem.map_layers

import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import com.kylecorry.trail_sense.shared.dem.DEM
import com.kylecorry.trail_sense.shared.dem.SlopeGrid
import com.kylecorry.trail_sense.shared.dem.colors.RuggednessDefaultColorMap
import com.kylecorry.trail_sense.shared.dem.getCellSizeX
import com.kylecorry.trail_sense.shared.dem.getCellSizeY
import com.kylecorry.trail_sense.shared.dem.getElevationTileSize
import com.kylecorry.trail_sense.shared.map_layers.tiles.Tile
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.tiles.TileSource
import kotlin.math.hypot
import kotlin.math.sqrt

class RuggednessMapTileSource : TileSource {

    private val colorMap = RuggednessDefaultColorMap()

    override suspend fun loadTile(context: Context, tile: Tile, params: Bundle): Bitmap? {
        val zoomLevel = tile.z.coerceIn(DEM.IMAGE_MIN_ZOOM_LEVEL, DEM.IMAGE_MAX_ZOOM_LEVEL)
        val bounds = tile.getBounds()

        val grid = SlopeGrid.fromZoomLevel(zoomLevel) ?: return null
        val resolution = grid.resolution

        val cellSizeX = getCellSizeX(resolution, bounds)
        val cellSizeY = getCellSizeY(resolution)
        val diagonalCellSize = hypot(cellSizeX, cellSizeY) / sqrt(2.0)
        val horizontal = cellSizeX * grid.neighborDistance
        val vertical = cellSizeY * grid.neighborDistance
        val diagonal = diagonalCellSize * grid.neighborDistance

        return DEM.getElevationImage(
            bounds,
            resolution,
            getElevationTileSize(resolution, bounds),
            neighborDistance = grid.neighborDistance,
            oceanColor = colorMap.getRuggednessColor(0f),
            inlandWaterColor = colorMap.getRuggednessColor(0f)
        ) { x, y, elevations ->
            colorMap.getRuggednessColor(elevations.ruggedness(x, y, horizontal, vertical, diagonal))
        }.apply {
            setHasAlpha(false)
        }
    }

    companion object {
        const val SOURCE_ID = "ruggedness"
    }
}

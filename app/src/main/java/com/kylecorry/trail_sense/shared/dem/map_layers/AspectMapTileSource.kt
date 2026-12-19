package com.kylecorry.trail_sense.shared.dem.map_layers

import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import com.kylecorry.andromeda.core.ui.Colors
import com.kylecorry.andromeda.core.ui.colormaps.RgbInterpolationColorMap
import com.kylecorry.sol.math.MathExtensions.toDegrees
import com.kylecorry.sol.math.trigonometry.Trigonometry
import com.kylecorry.trail_sense.shared.colors.AppColor
import com.kylecorry.trail_sense.shared.dem.DEM
import com.kylecorry.trail_sense.shared.dem.SlopeGrid
import com.kylecorry.trail_sense.shared.dem.SlopeThreshold
import com.kylecorry.trail_sense.shared.dem.getElevationTileSize
import com.kylecorry.trail_sense.shared.dem.getSlopeAspect
import com.kylecorry.trail_sense.shared.map_layers.tiles.Tile
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.tiles.TileSource

class AspectMapTileSource : TileSource {
    private val colorMap = RgbInterpolationColorMap(
        arrayOf(
            AppColor.Green.color,
            Colors.interpolate(AppColor.Green.color, AppColor.Blue.color, 0.5f),
            AppColor.Blue.color,
            AppColor.Purple.color,
            AppColor.Red.color,
            Colors.interpolate(AppColor.Red.color, AppColor.Orange.color, 0.5f),
            AppColor.Orange.color,
            AppColor.Yellow.color,
            AppColor.Green.color
        )
    )

    override suspend fun loadTile(context: Context, tile: Tile, params: Bundle): Bitmap? {
        val zoomLevel = tile.z.coerceIn(DEM.IMAGE_MIN_ZOOM_LEVEL, DEM.IMAGE_MAX_ZOOM_LEVEL)
        val bounds = tile.getBounds()

        val grid = SlopeGrid.fromZoomLevel(zoomLevel) ?: return null
        val resolution = grid.resolution

        return DEM.getSlopeImage(
            bounds,
            grid,
            getElevationTileSize(resolution, bounds),
            AppColor.Gray.color
        ) { dx, dy ->
            val squared = dx * dx + dy * dy
            if (FLAT_LIMIT.compare(dx, dy, squared) < 0) {
                return@getSlopeImage AppColor.Gray.color
            }

            val aspect = Trigonometry.remapAngle(
                getSlopeAspect(dx, dy).toDegrees(),
                180f,
                false,
                90f,
                false
            )
            colorMap.getColor(aspect / 360f)
        }.apply {
            setHasAlpha(false)
        }
    }

    companion object {
        private val FLAT_LIMIT = SlopeThreshold(1f)
        const val SOURCE_ID = "aspect"
    }

}

package com.kylecorry.trail_sense.tools.map.map_layers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.os.Bundle
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import com.kylecorry.andromeda.bitmaps.operations.Convert
import com.kylecorry.andromeda.bitmaps.operations.applyOperationsOrNull
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.trail_sense.shared.map_layers.tiles.Tile
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.tiles.TileSource
import com.kylecorry.trail_sense.tools.map.infrastructure.LandModel
import com.kylecorry.trail_sense.tools.map.infrastructure.LandPolygonRenderer

class BaseMapTileSource : TileSource {

    override suspend fun loadTile(
        context: Context,
        tile: Tile,
        params: Bundle
    ): Bitmap? = onIO {
        val bounds = tile.getBounds()
        val shapes = LandModel.getShapes()
        val area = RectF(
            bounds.west.toFloat(),
            bounds.south.toFloat(),
            bounds.east.toFloat(),
            bounds.north.toFloat()
        )
        val xScale = tile.size.width / area.width()
        val yScale = tile.size.height / area.height()

        val output = createBitmap(tile.size.width, tile.size.height)
        val canvas = Canvas(output)

        LandPolygonRenderer.draw(canvas, shapes.land, area, xScale, yScale, fillPaint(shapes.landColor))
        val onLand = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        for ((color, polygons) in shapes.coloredAreas) {
            val paint = fillPaint(color).apply { xfermode = onLand }
            LandPolygonRenderer.draw(canvas, polygons, area, xScale, yScale, paint)
        }
        LandPolygonRenderer.draw(
            canvas,
            shapes.lakes,
            area,
            xScale,
            yScale,
            fillPaint(DESTINATION_MAP_COLOR_LAKES)
        )
        canvas.drawColor(DESTINATION_MAP_COLOR_OCEAN, PorterDuff.Mode.DST_OVER)

        output.applyOperationsOrNull(Convert(Bitmap.Config.RGB_565))
    }

    private fun fillPaint(color: Int): Paint {
        return Paint().apply {
            this.color = color
            isAntiAlias = true
        }
    }

    companion object {
        const val SOURCE_ID = "base_map"
        val DESTINATION_MAP_COLOR_OCEAN = "#AAD3DF".toColorInt()
        val DESTINATION_MAP_COLOR_INLAND_WATER = "#AAD3DF".toColorInt()
        private val DESTINATION_MAP_COLOR_LAKES = DESTINATION_MAP_COLOR_INLAND_WATER
    }
}

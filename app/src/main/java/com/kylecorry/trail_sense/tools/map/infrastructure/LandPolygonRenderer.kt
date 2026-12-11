package com.kylecorry.trail_sense.tools.map.infrastructure

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

object LandPolygonRenderer {

    /**
     * Draws the polygons on an equirectangular canvas whose top left is the west and north of the area.
     * @param area the longitude (left, right) and latitude (top is the south, bottom is the north) bounds to draw
     * @param xScale pixels per degree of longitude
     * @param yScale pixels per degree of latitude
     */
    fun draw(
        canvas: Canvas,
        polygons: List<LandPolygon>,
        area: RectF,
        xScale: Float,
        yScale: Float,
        paint: Paint
    ) {
        // WHY: An area past the antimeridian sees the polygons on the other side of it
        for (shift in listOf(-360f, 0f, 360f)) {
            val shiftedArea = RectF(area).apply { offset(-shift, 0f) }
            for (polygon in polygons) {
                if (RectF.intersects(polygon.bounds, shiftedArea)) {
                    canvas.drawPath(toPath(polygon, shift, area, xScale, yScale), paint)
                }
            }
        }
    }

    private fun toPath(polygon: LandPolygon, shift: Float, area: RectF, xScale: Float, yScale: Float): Path {
        val path = Path().apply { fillType = Path.FillType.EVEN_ODD }
        for (ring in polygon.rings) {
            for (i in ring.indices step 2) {
                val x = (ring[i] + shift - area.left) * xScale
                val y = (area.bottom - ring[i + 1]) * yScale
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
        }
        return path
    }
}

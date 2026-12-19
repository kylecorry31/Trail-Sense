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
                    canvas.drawPath(toPath(polygon, shiftedArea, xScale, yScale), paint)
                }
            }
        }
    }

    private fun toPath(polygon: LandPolygon, area: RectF, xScale: Float, yScale: Float): Path {
        val path = Path().apply { fillType = Path.FillType.EVEN_ODD }
        for ((index, ring) in polygon.rings.withIndex()) {
            if (ring.isEmpty()) continue
            val sections = polygon.sections?.get(index)
            path.moveTo((ring[0] - area.left) * xScale, (area.bottom - ring[1]) * yScale)
            var i = 2
            while (i < ring.size) {
                val end = minOf((i / LandPolygon.SECTION_SIZE + 1) * LandPolygon.SECTION_SIZE, ring.size)
                val bounds = sections?.get(i / LandPolygon.SECTION_SIZE)
                if (bounds != null && !RectF.intersects(bounds, area)) {
                    // WHY: The chord between the endpoints stays outside the tile on the same side as the entire section.
                    path.lineTo((ring[i] - area.left) * xScale, (area.bottom - ring[i + 1]) * yScale)
                    i = end - 2
                }
                while (i < end) {
                    path.lineTo((ring[i] - area.left) * xScale, (area.bottom - ring[i + 1]) * yScale)
                    i += 2
                }
            }
            path.close()
        }
        return path
    }
}

package com.kylecorry.trail_sense.tools.map.infrastructure

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.kylecorry.sol.science.geography.projections.MercatorProjection
import kotlin.math.asinh
import kotlin.math.tan

object LandPolygonRenderer {

    /**
     * Draws the polygons on a Web Mercator canvas which is filled by the area.
     * @param area the longitude (left, right) and latitude (top is the south, bottom is the north) bounds to draw
     */
    fun draw(
        canvas: Canvas,
        polygons: List<LandPolygon>,
        area: RectF,
        paint: Paint
    ) {
        val xScale = canvas.width / area.width()
        val north = getMercatorY(area.bottom)
        val yScale = canvas.height / (north - getMercatorY(area.top))
        // WHY: An area past the antimeridian sees the polygons on the other side of it
        for (shift in listOf(-360f, 0f, 360f)) {
            val shiftedArea = RectF(area).apply { offset(-shift, 0f) }
            for (polygon in polygons) {
                if (RectF.intersects(polygon.bounds, shiftedArea)) {
                    canvas.drawPath(toPath(polygon, shiftedArea, xScale, north, yScale), paint)
                }
            }
        }
    }

    private fun toPath(polygon: LandPolygon, area: RectF, xScale: Float, north: Double, yScale: Double): Path {
        val path = Path().apply { fillType = Path.FillType.EVEN_ODD }
        for ((index, ring) in polygon.rings.withIndex()) {
            if (ring.isEmpty()) continue
            val sections = polygon.sections?.get(index)
            path.moveTo((ring[0] - area.left) * xScale, getY(ring[1], north, yScale))
            var i = 2
            while (i < ring.size) {
                val end = minOf((i / LandPolygon.SECTION_SIZE + 1) * LandPolygon.SECTION_SIZE, ring.size)
                val bounds = sections?.get(i / LandPolygon.SECTION_SIZE)
                if (bounds != null && !RectF.intersects(bounds, area)) {
                    // WHY: The chord between the endpoints stays outside the tile on the same side as the entire section.
                    path.lineTo((ring[i] - area.left) * xScale, getY(ring[i + 1], north, yScale))
                    i = end - 2
                }
                while (i < end) {
                    path.lineTo((ring[i] - area.left) * xScale, getY(ring[i + 1], north, yScale))
                    i += 2
                }
            }
            path.close()
        }
        return path
    }

    private fun getY(latitude: Float, north: Double, scale: Double): Float {
        return ((north - getMercatorY(latitude)) * scale).toFloat()
    }

    private fun getMercatorY(latitude: Float): Double {
        val clamped = latitude.toDouble().coerceIn(MercatorProjection.MIN_LATITUDE, MercatorProjection.MAX_LATITUDE)
        return asinh(tan(Math.toRadians(clamped)))
    }
}

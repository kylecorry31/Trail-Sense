package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.trail_maps.mapsforge

import org.mapsforge.core.model.LatLong
import org.mapsforge.core.util.MercatorProjection
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot

object LabelPlacer {

    private data class Point(val x: Double, val y: Double)

    private const val TEXT_ROOM = 1.15
    private const val MARGIN = 8.0
    private const val SPACING = 100.0
    private const val MAX_BEND_DEGREES = 40.0

    /**
     * @param line a line that has not been smoothed yet, smoothing only makes it shorter
     * @param textWidth the rendered width of the label in tile pixels
     * @param scale the renderer's display scale factor, for the theme's pixel based label spacing
     */
    fun canFitLabel(line: List<LatLong>, textWidth: Double, scale: Double, mapSize: Long): Boolean {
        val pixelsPerLongitude = mapSize / 360.0
        val maxPixelsPerLatitude = pixelsPerLongitude / cos(Math.toRadians(line.maxOf { abs(it.latitude) }))
        val windowLength = getWindowLength(textWidth, scale)
        var maxLength = 0.0
        for (i in 1 until line.size) {
            maxLength += hypot(
                (line[i].longitude - line[i - 1].longitude) * pixelsPerLongitude,
                (line[i].latitude - line[i - 1].latitude) * maxPixelsPerLatitude
            )
            if (maxLength >= windowLength) {
                return true
            }
        }
        return false
    }

    /**
     * @param textWidth the rendered width of the label in tile pixels
     * @param scale the renderer's display scale factor, for the theme's pixel based label spacing
     */
    fun findLabelSegments(
        line: Array<LatLong>,
        textWidth: Double,
        scale: Double,
        mapSize: Long
    ): List<Array<LatLong>> {
        if (line.size < 2) {
            return emptyList()
        }

        val points = line.map {
            Point(
                MercatorProjection.longitudeToPixelX(it.longitude, mapSize),
                MercatorProjection.latitudeToPixelY(it.latitude, mapSize)
            )
        }
        val windowLength = getWindowLength(textWidth, scale)
        val spacing = windowLength + SPACING * scale

        val arc = DoubleArray(points.size)
        for (i in 1 until points.size) {
            arc[i] = arc[i - 1] + hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y)
        }
        val boundaries = listOf(0.0) +
                (1 until points.lastIndex)
                    .filter { bend(points[it - 1], points[it], points[it + 1]) > MAX_BEND_DEGREES }
                    .map { arc[it] } +
                listOf(arc.last())

        val segments = ArrayList<Array<LatLong>>()
        var nextStart = 0.0
        for (i in 0 until boundaries.lastIndex) {
            val end = boundaries[i + 1]
            var start = maxOf(boundaries[i], nextStart)
            while (start + windowLength <= end) {
                segments.add(slice(points, arc, start, start + windowLength, mapSize))
                start += spacing
            }
            nextStart = start
        }
        return segments
    }

    private fun getWindowLength(textWidth: Double, scale: Double): Double {
        return textWidth * TEXT_ROOM + 2 * MARGIN * scale
    }

    private fun slice(
        points: List<Point>,
        arc: DoubleArray,
        from: Double,
        to: Double,
        mapSize: Long
    ): Array<LatLong> {
        val sliced = ArrayList<Point>()
        sliced.add(pointAt(points, arc, from))
        for (i in points.indices) {
            if (arc[i] > from && arc[i] < to) {
                sliced.add(points[i])
            }
        }
        sliced.add(pointAt(points, arc, to))
        return Array(sliced.size) {
            LatLong(
                MercatorProjection.pixelYToLatitude(sliced[it].y, mapSize),
                MercatorProjection.pixelXToLongitude(sliced[it].x, mapSize)
            )
        }
    }

    private fun pointAt(points: List<Point>, arc: DoubleArray, distance: Double): Point {
        var index = 1
        while (index < points.lastIndex && arc[index] < distance) {
            index++
        }
        val length = arc[index] - arc[index - 1]
        val fraction = if (length == 0.0) 0.0 else (distance - arc[index - 1]) / length
        return Point(
            points[index - 1].x + (points[index].x - points[index - 1].x) * fraction,
            points[index - 1].y + (points[index].y - points[index - 1].y) * fraction
        )
    }

    private fun bend(previous: Point, current: Point, next: Point): Double {
        val inX = current.x - previous.x
        val inY = current.y - previous.y
        val outX = next.x - current.x
        val outY = next.y - current.y
        return Math.toDegrees(abs(atan2(inX * outY - inY * outX, inX * outX + inY * outY)))
    }
}

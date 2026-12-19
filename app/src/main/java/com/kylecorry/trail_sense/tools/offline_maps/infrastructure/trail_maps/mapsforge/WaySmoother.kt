package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.trail_maps.mapsforge

import com.kylecorry.sol.math.filters.RDPFilter
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.util.MercatorProjection
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt
import kotlin.math.tan

object WaySmoother {

    private data class Point(val x: Double, val y: Double)

    private const val JITTER_PIXELS = 1.5f
    private const val ROUNDING_PASSES = 2
    private val MAX_ROUNDED_BEND_TANGENT = tan(Math.toRadians(50.0))
    private const val CORNER_CUT = 0.25

    fun smooth(line: Array<LatLong>, mapSize: Long): Array<LatLong> {
        if (line.size < 3 || line.first() == line.last()) {
            return line
        }

        var points = line.map {
            Point(
                MercatorProjection.longitudeToPixelX(it.longitude, mapSize),
                MercatorProjection.latitudeToPixelY(it.latitude, mapSize)
            )
        }
        points = RDPFilter<Point>(JITTER_PIXELS) { point, start, end ->
            distanceToLine(point, start, end)
        }.filter(points)
        repeat(ROUNDING_PASSES) { points = roundShallowBends(points) }

        return Array(points.size) {
            LatLong(
                MercatorProjection.pixelYToLatitude(points[it].y, mapSize),
                MercatorProjection.pixelXToLongitude(points[it].x, mapSize)
            )
        }
    }

    private fun roundShallowBends(points: List<Point>): List<Point> {
        if (points.size < 3) {
            return points
        }
        val rounded = ArrayList<Point>(points.size * 2)
        rounded.add(points.first())
        for (i in 1 until points.lastIndex) {
            val previous = points[i - 1]
            val current = points[i]
            val next = points[i + 1]
            if (isSharpTurn(previous, current, next)) {
                rounded.add(current)
            } else {
                rounded.add(towards(current, previous))
                rounded.add(towards(current, next))
            }
        }
        rounded.add(points.last())
        return rounded
    }

    private fun towards(from: Point, to: Point): Point {
        return Point(
            from.x + (to.x - from.x) * CORNER_CUT,
            from.y + (to.y - from.y) * CORNER_CUT
        )
    }

    private fun isSharpTurn(previous: Point, current: Point, next: Point): Boolean {
        val inX = current.x - previous.x
        val inY = current.y - previous.y
        val outX = next.x - current.x
        val outY = next.y - current.y
        val dot = inX * outX + inY * outY
        val cross = inX * outY - inY * outX
        return abs(cross) > MAX_ROUNDED_BEND_TANGENT * dot
    }

    private fun distanceToLine(point: Point, start: Point, end: Point): Float {
        val dx = end.x - start.x
        val dy = end.y - start.y
        val length = sqrt(dx * dx + dy * dy)
        if (length == 0.0) {
            return hypot(point.x - start.x, point.y - start.y).toFloat()
        }
        return (abs(dx * (start.y - point.y) - (start.x - point.x) * dy) / length).toFloat()
    }
}

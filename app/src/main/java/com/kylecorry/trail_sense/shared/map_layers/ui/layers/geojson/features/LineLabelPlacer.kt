package com.kylecorry.trail_sense.shared.map_layers.ui.layers.geojson.features

import com.kylecorry.sol.math.interpolation.Interpolation
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import kotlin.math.abs
import kotlin.math.asinh
import kotlin.math.atan
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

/**
 * @param next a point along the segment that gives the direction of the text
 */
internal class LineLabel(val location: Coordinate, val next: Coordinate)

internal object LineLabelPlacer {

    fun getLabels(
        lines: List<List<Coordinate>>,
        bounds: CoordinateBounds,
        zoom: Int
    ): List<List<LineLabel>> {
        val spacing = if (zoom <= 14) 0.04 * 2.0.pow(14 - zoom) else 0.024 * 2.0.pow(15 - zoom.coerceAtMost(19))
        val half = spacing / 2
        val center = bounds.center.longitude
        val width = bounds.widthDegrees() / 2 + half
        val columns = Interpolation.getMultiplesBetween(center - width, center + width, spacing)
        val rows = Interpolation.getMultiplesBetween(row(bounds.south) - half, row(bounds.north) + half, spacing)
        val cells = rows.flatMap { y -> columns.map { x -> Cell(x, y, half) } }

        return lines.map { line ->
            if (line.size < 2) return@map emptyList()
            val points = line.map {
                Point(center + Coordinate.toLongitude(it.longitude - center), row(it.latitude))
            }
            val left = points.minOf { it.x } - half
            val right = points.maxOf { it.x } + half
            val bottom = points.minOf { it.y } - half
            val top = points.maxOf { it.y } + half
            cells.mapNotNull {
                if (it.x in left..right && it.y in bottom..top) it.place(points) else null
            }
        }
    }

    // WHY: Fixed Mercator rows keep the spacing uniform near the poles and the labels stationary during pans.
    private fun row(latitude: Double): Double {
        return Math.toDegrees(asinh(tan(Math.toRadians(latitude))))
    }

    private class Point(val x: Double, val y: Double) {
        fun toCoordinate() = Coordinate(
            Math.toDegrees(atan(sinh(Math.toRadians(y)))),
            Coordinate.toLongitude(x)
        )
    }

    private class Cell(val x: Double, val y: Double, private val half: Double) {
        private val placed = mutableListOf<Point>()

        fun place(points: List<Point>): LineLabel? {
            var bestDistance = 2 * half * half
            var nearest: Point? = null
            var direction: Point? = null
            for (i in 1 until points.size) {
                val a = points[i - 1]
                val b = points[i]
                val dx = b.x - a.x
                val dy = b.y - a.y
                val lengthSquared = dx * dx + dy * dy
                if (lengthSquared == 0.0 || abs(dx) > 180) continue
                val t = (((x - a.x) * dx + (y - a.y) * dy) / lengthSquared).coerceIn(0.0, 1.0)
                val px = a.x + t * dx
                val py = a.y + t * dy
                val distance = (px - x) * (px - x) + (py - y) * (py - y)
                if (distance < bestDistance) {
                    bestDistance = distance
                    nearest = Point(px, py)
                    direction = Point(dx, dy)
                }
            }
            val point = nearest ?: return null
            val delta = direction ?: return null
            if (point.x !in (x - half)..<(x + half) || point.y !in (y - half)..<(y + half)) {
                return null
            }
            if (placed.any { abs(it.x - point.x) < half / 4 && abs(it.y - point.y) < half / 4 }) return null
            placed.add(point)
            val step = half / maxOf(abs(delta.x), abs(delta.y))
            val next = Point(point.x + delta.x * step, point.y + delta.y * step)
            return LineLabel(point.toCoordinate(), next.toCoordinate())
        }
    }
}

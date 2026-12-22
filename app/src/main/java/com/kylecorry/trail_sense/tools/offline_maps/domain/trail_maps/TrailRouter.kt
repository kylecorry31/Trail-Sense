package com.kylecorry.trail_sense.tools.offline_maps.domain.trail_maps

import com.kylecorry.sol.math.filters.RDPFilter
import com.kylecorry.sol.math.geometry.Geometry
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.andromeda_temp.LocalPlane
import java.util.PriorityQueue
import kotlin.math.floor
import kotlin.math.roundToInt

class TrailRouter(trails: List<List<Coordinate>>, roads: List<List<Coordinate>> = emptyList()) {

    private class Line(val points: List<Coordinate>, val weight: Double) {
        val ends = listOfNotNull(points.firstOrNull(), points.lastOrNull())
    }

    private class Segment(val start: Coordinate, val end: Coordinate, val weight: Double)

    private class Visit(val point: Coordinate, val cost: Double, val previous: Visit?)

    private val plane = LocalPlane((trails + roads).firstOrNull()?.firstOrNull() ?: Coordinate.zero)
    private val connections = mutableMapOf<Coordinate, MutableMap<Coordinate, Double>>()
    private val segments = connectLines(trails.map { Line(it, TRAIL_WEIGHT) } + roads.map { Line(it, ROAD_WEIGHT) })

    init {
        segments.forEach { connect(it.start, it.end, it.weight) }
    }

    fun snap(point: Coordinate, tolerance: Double): Coordinate {
        val segment = nearestSegment(point) ?: return point
        val snapped = nearestPoint(point, segment.start, segment.end)
        return if (distance(point, snapped) <= tolerance) snapped else point
    }

    /**
     * @param tolerance how close to a trail a point must be to count as on it, in meters
     * @return the points after the start, which is only the destination if no trail makes the route easier
     */
    fun route(start: Coordinate, destination: Coordinate, tolerance: Double): List<Coordinate> {
        val segment = nearestSegment(start) ?: return listOf(destination)
        val entrance = nearestPoint(start, segment.start, segment.end)
        connect(entrance, segment.start, segment.weight)
        connect(entrance, segment.end, segment.weight)

        val exit = findExit(entrance, destination, tolerance)
        val distanceToTrail = distance(start, entrance)
        val cost = distanceToTrail * OFF_TRAIL_WEIGHT + getWalkingCost(exit, destination)
        val straightCost = distance(start, destination) * OFF_TRAIL_WEIGHT
        if (distanceToTrail > tolerance && cost >= straightCost) return listOf(destination)

        val path = generateSequence(exit) { it.previous }.map { it.point }.distinct().toList().asReversed()
        val route = simplify(path).dropWhile { distance(start, it) < SAME_POINT_METERS }
        return if (distance(exit.point, destination) > tolerance) route + destination else route
    }

    private fun findExit(entrance: Coordinate, destination: Coordinate, tolerance: Double): Visit {
        val exits = visitReachable(entrance).asSequence().flatMap { visit ->
            connections.getValue(visit.point).asSequence()
                .filter { (_, weight) -> weight != OFF_TRAIL_WEIGHT }
                .map { (next, weight) ->
                    val point = nearestPoint(destination, visit.point, next)
                    Visit(point, visit.cost + distance(visit.point, point) * weight, visit)
                }
        }
        return exits.minWith(
            compareBy(
                { getSnapDistance(it, destination, tolerance) },
                { getWalkingCost(it, destination) }
            )
        )
    }

    // WHY: Whole centimeters, because reaching an exit from either end of its segment gives slightly different points.
    private fun getSnapDistance(exit: Visit, destination: Coordinate, tolerance: Double): Int {
        return (distance(exit.point, destination).coerceAtMost(tolerance) * 100).roundToInt()
    }

    private fun getWalkingCost(exit: Visit, destination: Coordinate): Double {
        return exit.cost + distance(exit.point, destination) * OFF_TRAIL_WEIGHT
    }

    private fun visitReachable(entrance: Coordinate): Collection<Visit> {
        val visits = mutableMapOf<Coordinate, Visit>()
        val queue = PriorityQueue<Visit>(compareBy { it.cost })
        queue.add(Visit(entrance, 0.0, null))
        while (queue.isNotEmpty()) {
            val visit = queue.remove()
            if (visit.point in visits) continue
            visits[visit.point] = visit
            for ((next, weight) in connections.getValue(visit.point)) {
                if (next !in visits) queue.add(Visit(next, visit.cost + distance(visit.point, next) * weight, visit))
            }
        }
        return visits.values
    }

    private fun simplify(path: List<Coordinate>): List<Coordinate> {
        val filter = RDPFilter<Coordinate>(SIMPLIFY_TOLERANCE_METERS) { point, a, b ->
            distance(point, nearestPoint(point, a, b)).toFloat()
        }
        return filter.filter(path)
    }

    private fun connect(a: Coordinate, b: Coordinate, weight: Double) {
        connections.getOrPut(a) { mutableMapOf() }.merge(b, weight, ::minOf)
        connections.getOrPut(b) { mutableMapOf() }.merge(a, weight, ::minOf)
    }

    // WHY: Lines can meet at a tile boundary without sharing a point.
    private fun connectLines(lines: List<Line>): List<Segment> {
        val endsByCell = lines.flatMap { line -> line.ends.map { it to line.weight } }.distinct()
            .groupBy { (end, _) -> cell(end.latitude) to cell(end.longitude) }
        return lines.flatMap { line ->
            line.points.zipWithNext().flatMap { (a, b) ->
                val crossings = cellsBetween(a.latitude, b.latitude)
                    .flatMap { row -> cellsBetween(a.longitude, b.longitude).map { row to it } }
                    .flatMap { endsByCell[it].orEmpty() }
                    .filter { (end, _) -> end != a && end != b }
                    .map { (end, weight) -> Segment(end, nearestPoint(end, a, b), OFF_TRAIL_WEIGHT) to weight }
                    .filter { (crossing, weight) ->
                        distance(crossing.start, crossing.end) < getMaxGap(weight, line.weight)
                    }
                    .map { it.first }
                val points = listOf(a) + crossings.map { it.end }.sortedBy { distance(a, it) } + b
                crossings + points.zipWithNext { start, end -> Segment(start, end, line.weight) }
            }
        }
    }

    // WHY: Trails often stop at a parking lot, but the legs of a switchback are close together and must not join.
    private fun getMaxGap(endWeight: Double, lineWeight: Double): Double {
        return if (endWeight == TRAIL_WEIGHT && lineWeight == ROAD_WEIGHT) MAX_ROAD_GAP_METERS else TOUCHING_METERS
    }

    private fun cell(degrees: Double) = floor(degrees / CELL_DEGREES).toInt()

    private fun cellsBetween(a: Double, b: Double) = cell(minOf(a, b)) - 1..cell(maxOf(a, b)) + 1

    private fun nearestSegment(point: Coordinate): Segment? {
        return segments.filter { it.weight != OFF_TRAIL_WEIGHT }
            .minByOrNull { distance(point, nearestPoint(point, it.start, it.end)) }
    }

    // WHY: The geodesic functions in Sol are too slow to run on every segment of a map.
    private fun distance(a: Coordinate, b: Coordinate): Double {
        return plane.toMeters(a).distanceTo(plane.toMeters(b)).toDouble()
    }

    private fun nearestPoint(point: Coordinate, a: Coordinate, b: Coordinate): Coordinate {
        val location = plane.toMeters(point)
        val start = plane.toMeters(a)
        val end = plane.toMeters(b)
        return plane.toCoordinate(
            Geometry.snapToLine(location.x, location.y, start.x, start.y, end.x, end.y)
        )
    }

    private companion object {
        const val CELL_DEGREES = 0.001
        const val TOUCHING_METERS = 0.75
        const val MAX_ROAD_GAP_METERS = 40.0
        const val SAME_POINT_METERS = 0.15
        const val SIMPLIFY_TOLERANCE_METERS = 4f
        const val TRAIL_WEIGHT = 1.0
        const val ROAD_WEIGHT = 2.0
        const val OFF_TRAIL_WEIGHT = 4.0
    }
}

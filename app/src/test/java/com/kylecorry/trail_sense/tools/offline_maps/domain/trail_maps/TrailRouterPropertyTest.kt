package com.kylecorry.trail_sense.tools.offline_maps.domain.trail_maps

import com.kylecorry.lynx.anyBoolean
import com.kylecorry.lynx.anyDouble
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.anyWeighted
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.sol.math.geometry.Geometry
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.andromeda_temp.LocalPlane
import com.kylecorry.trail_sense.test_utils.anyPermutation
import org.junit.jupiter.api.Test

/**
 * Routing along the trails and roads of an offline map.
 * Generated: up to 5 trails and 5 roads on a grid (about 40 m spacing) so that they connect into networks,
 * a start and destination on or around the grid, and a tolerance from 0 to 100 m.
 * Also generates chains of forks with a known shortest route.
 */
class TrailRouterPropertyTest {

    // A map and one routing request. Tolerance: how far (meters) a point may be from a line and still use it.
    private data class TrailMap(
        val trails: List<List<Coordinate>>,
        val roads: List<List<Coordinate>>,
        val start: Coordinate,
        val destination: Coordinate,
        val tolerance: Double
    ) {
        val router get() = TrailRouter(trails, roads)
    }

    private val origin = Coordinate(41.5, -72.5)
    // Flat x, y meters around the grid, used to measure distances independently of the router
    private val plane = LocalPlane(origin)

    // Allowed rounding error in meters
    private val slack = 0.5

    // A point on the grid
    private fun anyGridPoint() = anyValue {
        Coordinate(origin.latitude + anyInt(0, 6).value * 0.0004, origin.longitude + anyInt(0, 6).value * 0.0005)
    }

    private fun anyPointAroundGrid() = anyValue {
        Coordinate(
            origin.latitude + anyDouble(-0.001, 0.0035).value,
            origin.longitude + anyDouble(-0.001, 0.004).value
        )
    }

    // A point on the grid a third of the time, otherwise anywhere around it
    private fun anyPoint() = anyWeighted(1 to anyGridPoint(), 2 to anyPointAroundGrid())

    // Map lines always have at least two points
    private fun anyLines() = anyList(anyList(anyGridPoint(), 2..5), 0..5)

    private fun anyTrailMap() = anyValue {
        TrailMap(
            trails = anyLines().value,
            roads = anyLines().value,
            start = anyPoint().value,
            destination = anyPoint().value,
            tolerance = anyDouble(0.0, 100.0).value
        )
    }

    private fun distance(a: Coordinate, b: Coordinate): Float {
        return plane.toMeters(a).distanceTo(plane.toMeters(b))
    }

    // Meters from a point to the closest trail or road, checking every segment. Huge when there are none.
    private fun TrailMap.distanceToNearestLine(point: Coordinate): Float {
        val location = plane.toMeters(point)
        val segments = (trails + roads).flatMap { it.zipWithNext() }
        return segments.minOfOrNull { (a, b) ->
            val start = plane.toMeters(a)
            val end = plane.toMeters(b)
            location.distanceTo(Geometry.snapToLine(location.x, location.y, start.x, start.y, end.x, end.y))
        } ?: Float.MAX_VALUE
    }

    private fun TrailMap.route() = router.route(start, destination, tolerance)

    // An empty route means you stay at the start, so the start must then be close enough
    @Test
    fun `a route ends within the tolerance of the destination`() {
        checkThat(anyTrailMap()).satisfies { map ->
            // The route is empty when the start is already close enough
            val end = map.route().lastOrNull() ?: map.start
            distance(end, map.destination) <= map.tolerance + slack
        }
    }

    // The final step to the destination may leave the trail
    @Test
    fun `every turn in a route is on a trail or road`() {
        checkThat(anyTrailMap()).satisfies { map ->
            // The final step to the destination can leave the trail
            val turns = map.route().filterNot { it == map.destination }
            turns.all { map.distanceToNearestLine(it) < 1f }
        }
    }

    // Only points clearly within the tolerance are checked, and they must end up within 1 m of a line
    @Test
    fun `a point near a trail or road snaps onto it`() {
        checkThat(anyTrailMap()).satisfies { map ->
            val snapped = map.router.snap(map.destination, map.tolerance)
            val isNearLine = map.distanceToNearestLine(map.destination) <= map.tolerance - slack
            !isNearLine || map.distanceToNearestLine(snapped) < 1f
        }
    }

    @Test
    fun `snapping never moves a point farther than the tolerance`() {
        checkThat(anyTrailMap()).satisfies { map ->
            val snapped = map.router.snap(map.destination, map.tolerance)
            distance(snapped, map.destination) <= map.tolerance + slack
        }
    }

    private data class Forks(val trails: List<List<Coordinate>>, val shortestPath: List<Coordinate>)

    // Each fork reunites at the next junction. Keep the shorter bends on one side so the
    // junctions remain sharp turns after route simplification.
    private fun anyForks() = anyValue {
        val trails = mutableListOf<List<Coordinate>>()
        val shortestPath = mutableListOf(origin)
        val side = if (anyBoolean().value) 1 else -1
        repeat(anyInt(2, 6).value) {
            val start = shortestPath.last()
            val end = Coordinate(start.latitude, start.longitude + 0.001)
            val middle = (start.longitude + end.longitude) / 2
            val near = Coordinate(start.latitude + side * anyDouble(0.0002, 0.0004).value, middle)
            val far = Coordinate(start.latitude - side * anyDouble(0.0005, 0.0008).value, middle)

            trails.add(listOf(start, near, end))
            trails.add(listOf(start, far, end))
            shortestPath.add(near)
            shortestPath.add(end)
        }
        val paths = anyPermutation(trails).value.map { if (anyBoolean().value) it.reversed() else it }
        Forks(paths, shortestPath)
    }

    @Test
    fun `a route takes the shorter branch at every successive fork`() {
        checkThat(anyForks()).satisfies { (trails, shortestPath) ->
            val router = TrailRouter(trails)
            val route = router.route(shortestPath.first(), shortestPath.last(), 1.0)
            val expected = shortestPath.drop(1)
            route.size == expected.size && route.zip(expected).all { (a, b) -> distance(a, b) < slack }
        }
    }
}

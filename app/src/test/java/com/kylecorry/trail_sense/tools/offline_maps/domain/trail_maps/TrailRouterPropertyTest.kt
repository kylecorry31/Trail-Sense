package com.kylecorry.trail_sense.tools.offline_maps.domain.trail_maps

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseDouble
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.everySample
import com.kylecorry.sol.math.geometry.Geometry
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.andromeda_temp.LocalPlane
import org.junit.jupiter.api.Test
import kotlin.random.Random

/**
 * Routing along the trails and roads of an offline map.
 * Generated: up to 5 trails and 5 roads on a grid (about 40 m spacing) so that they connect into networks,
 * a start and destination on or around the grid, and a tolerance from 0 to 100 m.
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
    private fun Random.gridPoint(): Coordinate {
        return Coordinate(origin.latitude + edgeCaseInt(0..6) * 0.0004, origin.longitude + edgeCaseInt(0..6) * 0.0005)
    }

    // A point on the grid a third of the time, otherwise anywhere around it
    private fun Random.anyPoint(): Coordinate {
        if (nextInt(3) == 0) return gridPoint()
        return Coordinate(
            origin.latitude + edgeCaseDouble(-0.001, 0.0035),
            origin.longitude + edgeCaseDouble(-0.001, 0.004)
        )
    }

    // Map lines always have at least two points
    private fun Random.lines() = List(edgeCaseInt(0..5)) { List(edgeCaseInt(2..5)) { gridPoint() } }

    private fun Random.trailMap() = TrailMap(lines(), lines(), anyPoint(), anyPoint(), edgeCaseDouble(0.0, 100.0))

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
        checkThat(everySample { trailMap() }).satisfies { map ->
            // The route is empty when the start is already close enough
            val end = map.route().lastOrNull() ?: map.start
            distance(end, map.destination) <= map.tolerance + slack
        }
    }

    // The final step to the destination may leave the trail
    @Test
    fun `every turn in a route is on a trail or road`() {
        checkThat(everySample { trailMap() }).satisfies { map ->
            // The final step to the destination can leave the trail
            val turns = map.route().filterNot { it == map.destination }
            turns.all { map.distanceToNearestLine(it) < 1f }
        }
    }

    // Only points clearly within the tolerance are checked, and they must end up within 1 m of a line
    @Test
    fun `a point near a trail or road snaps onto it`() {
        checkThat(everySample { trailMap() }).satisfies { map ->
            val snapped = map.router.snap(map.destination, map.tolerance)
            val isNearLine = map.distanceToNearestLine(map.destination) <= map.tolerance - slack
            !isNearLine || map.distanceToNearestLine(snapped) < 1f
        }
    }

    @Test
    fun `snapping never moves a point farther than the tolerance`() {
        checkThat(everySample { trailMap() }).satisfies { map ->
            val snapped = map.router.snap(map.destination, map.tolerance)
            distance(snapped, map.destination) <= map.tolerance + slack
        }
    }
}

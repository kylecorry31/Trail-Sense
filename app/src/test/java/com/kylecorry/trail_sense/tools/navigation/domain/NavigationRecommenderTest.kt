package com.kylecorry.trail_sense.tools.navigation.domain

import com.kylecorry.sol.math.Range
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.tools.beacons.domain.Beacon
import com.kylecorry.trail_sense.tools.paths.domain.Path
import com.kylecorry.trail_sense.tools.paths.domain.PathDirection
import com.kylecorry.trail_sense.tools.paths.domain.PathMetadata
import com.kylecorry.trail_sense.tools.paths.domain.PathOwner
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import com.kylecorry.trail_sense.tools.paths.domain.PathStyle
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant

internal class NavigationRecommenderTest {

    private val recommender = NavigationRecommender()
    private val location = Coordinate(0.0, 0.0)
    private val now = Instant.parse("2026-01-02T00:00:00Z")

    @Test
    fun `recommends the three closest visible beacons within 5 km`() {
        val beacons = listOf(
            beacon(1, 0.04),
            beacon(2, 0.01),
            beacon(3, 0.001, visible = false),
            beacon(4, 0.001, temporary = true),
            beacon(5, 0.03),
            beacon(6, 0.02),
            beacon(7, 0.1)
        )

        val nearby = recommender.getNearbyBeacons(location, beacons, false)

        assertEquals(listOf(2L, 6L, 5L), nearby.map { it.id })
    }

    @Test
    fun `includes hidden beacons when asked`() {
        val beacons = listOf(beacon(1, 0.01, visible = false), beacon(2, 0.001, temporary = true))

        val nearby = recommender.getNearbyBeacons(location, beacons, true)

        assertEquals(listOf(1L), nearby.map { it.id })
    }

    @Test
    fun `includes hidden paths only when asked`() {
        val visible = path(1, PathOwner.User, Duration.ZERO)
        val hidden = path(2, PathOwner.User, Duration.ZERO).let {
            it.copy(style = it.style.copy(visible = false))
        }
        val paths = listOf(visible, hidden)

        assertEquals(listOf(1L, 2L), recommender.getNearbyPathCandidates(location, paths, true).map { it.id })
        assertEquals(listOf(1L), recommender.getNearbyPathCandidates(location, paths, false).map { it.id })
    }

    @Test
    fun `recommends the recording backtrack path over a more recent one`() {
        val paths = listOf(
            path(1, PathOwner.Backtrack, Duration.ofDays(3)),
            path(2, PathOwner.Backtrack, Duration.ofHours(1))
        )

        assertEquals(1L, recommender.getRecentBacktrackPath(paths, 1L, now)?.id)
        assertEquals(2L, recommender.getRecentBacktrackPath(paths, null, now)?.id)
    }

    @Test
    fun `ignores old backtrack paths and user paths`() {
        val paths = listOf(
            path(1, PathOwner.Backtrack, Duration.ofHours(25)),
            path(2, PathOwner.User, Duration.ofHours(1))
        )

        assertNull(recommender.getRecentBacktrackPath(paths, null, now))
    }

    @Test
    fun `recommends the two closest paths within 5 km`() {
        val paths = (1L..4L).map { path(it, PathOwner.User, Duration.ZERO) }
        val waypoints = mapOf(
            1L to line(1, 0.03),
            2L to line(2, 0.1),
            3L to line(3, 0.01),
            4L to line(4, 0.02)
        )

        val nearby = recommender.getNearbyPaths(location, paths, waypoints)

        assertEquals(listOf(3L, 4L), nearby.map { it.first.id })
    }

    @Test
    fun `measures the distance to the closest part of a path`() {
        val approach = recommender.getPathApproach(location, line(1, 0.01))!!

        assertEquals(1112f, approach.distance, 5f)
    }

    @Test
    fun `has no distance to a path without length`() {
        assertNull(recommender.getPathApproach(location, listOf(point(1, 0.0, 0.0))))
    }

    @Test
    fun `follows a path towards its far end`() {
        val points = listOf(point(2, 0.0, 0.02), point(1, 0.0, 0.0))

        assertEquals(PathDirection.ToEnd, recommender.getPathDirection(location, points, false))
        assertEquals(
            PathDirection.ToStart,
            recommender.getPathDirection(Coordinate(0.0, 0.02), points, false)
        )
        assertEquals(PathDirection.ToStart, recommender.getPathDirection(location, points, true))
    }

    @Test
    fun `has no path direction when both ends are as far`() {
        val points = listOf(point(1, 0.0, -0.01), point(2, 0.0, 0.01))

        assertNull(recommender.getPathDirection(location, points, false))
    }

    private fun beacon(id: Long, latitude: Double, visible: Boolean = true, temporary: Boolean = false): Beacon {
        return Beacon(id, "$id", Coordinate(latitude, 0.0), visible = visible, temporary = temporary)
    }

    private fun path(id: Long, owner: PathOwner, age: Duration): Path {
        val end = now.minus(age)
        val metadata = PathMetadata(
            Distance.meters(100f),
            2,
            Range(end.minusSeconds(60), end),
            CoordinateBounds.empty
        )
        return Path(id, null, PathStyle.default(), metadata, owner = owner)
    }

    private fun line(pathId: Long, latitude: Double): List<PathPoint> {
        return listOf(
            point(1, latitude, -0.01, pathId),
            point(2, latitude, 0.01, pathId)
        )
    }

    private fun point(id: Long, latitude: Double, longitude: Double, pathId: Long = 1): PathPoint {
        return PathPoint(id, pathId, Coordinate(latitude, longitude))
    }
}

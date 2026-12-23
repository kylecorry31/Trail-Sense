package com.kylecorry.trail_sense.tools.paths.infrastructure.persistence

import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.test_utils.TestData
import com.kylecorry.trail_sense.test_utils.TestUtils
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Duration
import java.time.Instant

class PathServiceTest {

    private val service = PathService.getInstance(TestUtils.context)

    @Before
    @After
    fun clearData() {
        TestData.clear()
    }

    @Test
    fun updateWaypointsKeepsIdsWhenNoPointsAreAdded() = runBlocking {
        val id = TestData.addPath("Path", listOf(point(1.0), point(2.0)))
        val original = points(id)
        val edited = listOf(original[0].copy(coordinate = Coordinate(1.5, 1.0)), original[1])

        service.updateWaypoints(id, edited)

        assertEquals(edited, points(id))
    }

    @Test
    fun updateWaypointsKeepsPointsRecordedDuringTheEditAtTheEnd() = runBlocking {
        val id = TestData.addPath("Path", listOf(point(1.0), point(2.0)))
        val original = points(id)
        service.addWaypoint(point(3.0).copy(pathId = id))

        service.updateWaypoints(id, listOf(point(0.0), original[0], point(1.5), original[1], point(2.5)))

        assertEquals(listOf(0.0, 1.0, 1.5, 2.0, 2.5, 3.0), points(id).map { it.coordinate.latitude })
        assertEquals(6, service.getPath(id)!!.metadata.waypoints)
    }

    @Test
    fun cleanKeepsUntimedPointsUntilTheNextRecordedPointExpires() = runBlocking {
        val now = Instant.now()
        val old = now.minus(Duration.ofDays(1000))
        val id = TestData.addPath(
            "Path",
            listOf(point(1.0), point(2.0, old), point(3.0), point(4.0, now), point(5.0)),
            temporary = true
        )

        service.clean()

        assertEquals(listOf(3.0, 4.0, 5.0), points(id).map { it.coordinate.latitude })
    }

    @Test
    fun cleanDeletesUntimedPointsWhenAllRecordedPointsExpired() = runBlocking {
        val old = Instant.now().minus(Duration.ofDays(1000))
        val id = TestData.addPath("Path", listOf(point(1.0, old), point(2.0)), temporary = true)

        service.clean()

        assertEquals(null, service.getPath(id))
    }

    private suspend fun points(id: Long) = service.getWaypoints(id).sortedBy { it.id }

    private fun point(latitude: Double, time: Instant? = null): PathPoint {
        return PathPoint(0, 0, Coordinate(latitude, 1.0), 10f, time)
    }
}

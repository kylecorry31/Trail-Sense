package com.kylecorry.trail_sense.tools.paths.ui

import com.kylecorry.sol.math.Range
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.DistanceUnits
import com.kylecorry.trail_sense.tools.paths.domain.LineStyle
import com.kylecorry.trail_sense.tools.paths.domain.Path
import com.kylecorry.trail_sense.tools.paths.domain.PathDirection
import com.kylecorry.trail_sense.tools.paths.domain.PathMetadata
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import com.kylecorry.trail_sense.tools.paths.domain.PathPointColoringStyle
import com.kylecorry.trail_sense.tools.paths.domain.PathStyle
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant

class PathOverviewScreenTest {

    private val points = listOf(
        PathPoint(2, 1, Coordinate(0.0, 0.01), 120f),
        PathPoint(1, 1, Coordinate(0.0, 0.0), 100f),
        PathPoint(3, 1, Coordinate(0.0, 0.02), 90f)
    )
    private val stats = PathStats.from(points, 0f)

    @Test
    fun `has no screen until the path is loaded`() {
        assertNull(PathOverviewScreen.from(null, stats, DistanceUnits.Meters))
        assertNull(PathSelection.from(null, 1))
    }

    @Test
    fun `shows the path while the points are loading`() {
        val screen = getScreen(stats = PathStats.empty)

        assertNull(screen.elevationRange)
        assertEquals(Duration.ZERO, screen.duration)
        assertTrue(screen.canFollow)
    }

    @Test
    fun `cannot follow a path without a distance`() {
        assertFalse(getScreen(path(distance = 0f)).canFollow)
    }

    @Test
    fun `uses the recorded duration when it is long enough`() {
        assertEquals(Duration.ofSeconds(61), getScreen(path(recorded = Duration.ofSeconds(61))).duration)
        assertEquals(stats.hikingDuration, getScreen(path(recorded = Duration.ofMinutes(1))).duration)
        assertEquals(stats.hikingDuration, getScreen(path(recorded = null)).duration)
    }

    @Test
    fun `converts distances to the user units`() {
        val screen = getScreen(units = DistanceUnits.Feet)

        assertEquals(DistanceUnits.Feet, screen.elevationGain.units)
        assertEquals(DistanceUnits.Feet, screen.elevationLoss.units)
        assertEquals(DistanceUnits.Feet, screen.elevationRange?.start?.units)
        assertEquals(65.6f, screen.elevationGain.value, 0.1f)
    }

    @Test
    fun `orders points from newest to oldest`() {
        assertEquals(listOf(3L, 2L, 1L), stats.points.map { it.id })
        assertEquals(3L, stats.lowestPoint?.id)
        assertEquals(2L, stats.highestPoint?.id)
    }

    @Test
    fun `calculates slopes without changing the original points`() {
        val (newest, middle, oldest) = stats.points

        assertTrue(oldest.slope > 0f)
        assertTrue(middle.slope < 0f)
        assertEquals(middle.slope, newest.slope)
        assertTrue(points.all { it.slope == 0f })
    }

    @Test
    fun `handles paths with few points`() {
        assertEquals(PathStats.empty.points, PathStats.from(emptyList(), 0.5f).points)
        assertEquals(points.take(1), PathStats.from(points.take(1), 0.5f).points)
    }

    @Test
    fun `clears the selection when the point is deleted`() {
        val screen = getScreen()

        assertEquals(2L, PathSelection.from(screen, 2)?.point?.id)
        assertNull(PathSelection.from(screen, 4)?.point)
        assertNull(PathSelection.from(screen, null)?.point)
    }

    @Test
    fun `recommends a direction only when the location is known`() {
        val nearEnd = Coordinate(0.0, 0.019)

        assertNull(stats.getRecommendedDirection(null, false))
        assertEquals(PathDirection.ToStart, stats.getRecommendedDirection(nearEnd, false))
        assertEquals(PathDirection.ToStart, stats.getRecommendedDirection(null, true))
        assertNull(PathStats.empty.getRecommendedDirection(nearEnd, true))
    }

    private fun getScreen(
        path: Path = path(),
        stats: PathStats = this.stats,
        units: DistanceUnits = DistanceUnits.Meters
    ) = PathOverviewScreen.from(path, stats, units)!!

    private fun path(distance: Float = 2000f, recorded: Duration? = null): Path {
        val start = Instant.ofEpochSecond(1000)
        val times = recorded?.let { Range(start, start.plus(it)) }
        return Path(
            1,
            "Path",
            PathStyle(LineStyle.Dotted, PathPointColoringStyle.None, 0, true),
            PathMetadata(Distance.meters(distance), 3, times, CoordinateBounds.empty)
        )
    }
}

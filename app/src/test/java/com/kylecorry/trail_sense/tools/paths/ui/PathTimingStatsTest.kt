package com.kylecorry.trail_sense.tools.paths.ui

import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant

class PathTimingStatsTest {

    @Test
    fun `has no summary without two times`() {
        assertNull(PathTimingStats.getSummary(emptyList()))
        assertNull(PathTimingStats.getSummary(listOf(point(0), point(null))))
    }

    @Test
    fun `summarizes the minutes between points`() {
        val summary = PathTimingStats.getSummary(listOf(point(240), point(0), point(60)))!!

        assertTrue(summary.contains("Mean: 2.0"))
        assertTrue(summary.contains("Max: 3.0"))
    }

    private fun point(seconds: Long?): PathPoint {
        return PathPoint(0, 1, Coordinate.zero, time = seconds?.let { Instant.ofEpochSecond(it) })
    }
}

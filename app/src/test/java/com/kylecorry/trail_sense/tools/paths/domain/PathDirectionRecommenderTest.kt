package com.kylecorry.trail_sense.tools.paths.domain

import com.kylecorry.sol.units.Coordinate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PathDirectionRecommenderTest {

    private val start = Coordinate(0.0, 0.0)
    private val end = Coordinate(0.0, 1.0)

    @Test
    fun `recommends to end when nearer the start`() {
        val direction = recommend(location = Coordinate(0.0, 0.1))

        assertEquals(PathDirection.ToEnd, direction)
    }

    @Test
    fun `recommends to start when nearer the end`() {
        val direction = recommend(location = Coordinate(0.0, 0.9))

        assertEquals(PathDirection.ToStart, direction)
    }

    @Test
    fun `recommends to start while recording even if nearer the start`() {
        val direction = recommend(location = Coordinate(0.0, 0.1), isRecording = true)

        assertEquals(PathDirection.ToStart, direction)
    }

    @Test
    fun `recommends to end when the start and end are near each other`() {
        val nearbyEnd = Coordinate(0.0, 0.0001)

        assertEquals(PathDirection.ToEnd, recommend(end = nearbyEnd, location = nearbyEnd))
        assertEquals(PathDirection.ToEnd, recommend(end = nearbyEnd, location = start))
    }

    @Test
    fun `recommends to start while recording even if the start and end are near each other`() {
        val direction = recommend(end = Coordinate(0.0, 0.0001), location = start, isRecording = true)

        assertEquals(PathDirection.ToStart, direction)
    }

    @Test
    fun `has no recommendation when equidistant`() {
        assertNull(recommend(location = Coordinate(0.0, 0.5)))
    }

    private fun recommend(
        location: Coordinate,
        end: Coordinate = this.end,
        isRecording: Boolean = false
    ): PathDirection? {
        return PathDirectionRecommender.recommend(start, end, location, isRecording)
    }
}

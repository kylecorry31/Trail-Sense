package com.kylecorry.trail_sense.tools.paths.infrastructure

import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.tools.paths.domain.IPathService
import com.kylecorry.trail_sense.tools.paths.domain.LineStyle
import com.kylecorry.trail_sense.tools.paths.domain.Path
import com.kylecorry.trail_sense.tools.paths.domain.PathMetadata
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import com.kylecorry.trail_sense.tools.paths.domain.PathPointColoringStyle
import com.kylecorry.trail_sense.tools.paths.domain.PathStyle
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

class PathLoaderTest {

    private val service = mock<IPathService> {
        onBlocking { getBacktrackPathId() } doReturn BACKTRACK_ID
        onBlocking { getWaypoints(any<List<Long>>()) } doAnswer { invocation ->
            invocation.getArgument<List<Long>>(0).associateWith { listOf(PathPoint(it, it, Coordinate.zero)) }
        }
    }
    private val paths = listOf(path(BACKTRACK_ID, 0.0), path(2, 0.0), path(3, 20.0))

    @Test
    fun `keeps backtrack and paths in bounds`() = runBlocking {
        val loader = PathLoader(service)
        loader.update(paths, CoordinateBounds(21.0, 21.0, 19.0, 19.0))
        assertEquals(setOf(BACKTRACK_ID, 3L), loader.points.keys)
        loader.update(paths, CoordinateBounds(1.0, 1.0, -1.0, -1.0))
        assertEquals(setOf(BACKTRACK_ID, 2L), loader.points.keys)
    }

    private fun path(id: Long, location: Double) = Path(
        id,
        null,
        PathStyle(LineStyle.Solid, PathPointColoringStyle.None, 0, true),
        PathMetadata(
            Distance.meters(0f),
            1,
            null,
            CoordinateBounds(location + 0.1, location + 0.1, location, location)
        )
    )

    companion object {
        private const val BACKTRACK_ID = 1L
    }
}

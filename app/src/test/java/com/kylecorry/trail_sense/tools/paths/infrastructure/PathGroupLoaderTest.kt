package com.kylecorry.trail_sense.tools.paths.infrastructure

import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.shared.colors.AppColor
import com.kylecorry.trail_sense.shared.grouping.lists.GroupedList
import com.kylecorry.trail_sense.tools.paths.domain.IPath
import com.kylecorry.trail_sense.tools.paths.domain.IPathService
import com.kylecorry.trail_sense.tools.paths.domain.LineStyle
import com.kylecorry.trail_sense.tools.paths.domain.Path
import com.kylecorry.trail_sense.tools.paths.domain.PathGroup
import com.kylecorry.trail_sense.tools.paths.domain.PathMetadata
import com.kylecorry.trail_sense.tools.paths.domain.PathPointColoringStyle
import com.kylecorry.trail_sense.tools.paths.domain.PathStyle
import com.kylecorry.trail_sense.tools.paths.domain.PathSummary
import com.kylecorry.trail_sense.tools.paths.ui.PathSortMethod
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class PathGroupLoaderTest {

    private val service = mock<IPathService>()

    @ParameterizedTest
    @CsvSource(
        "MostRecent, 10 4 1 11",
        "Longest, 10 1 4 11",
        "Shortest, 4 10 1 11",
        "Closest, 1 10 4 11",
        "Name, 4 1 11 10"
    )
    fun `sorts groups by their contents`(sort: PathSortMethod, expected: String) = runBlocking {
        val items = listOf(
            PathGroup(11, "C"),
            path(1, "B", 30f, 1.0),
            PathGroup(10, "D"),
            path(4, "A", 10f, 4.0)
        )
        val summaries = mapOf(
            10L to listOf(
                PathSummary(2, 20f, Coordinate(5.0, 0.0)),
                PathSummary(5, 40f, Coordinate(2.0, 0.0))
            )
        )
        whenever(service.getPathList(7)).thenReturn(GroupedList(items, summaries) { PathSummary.from(it as Path) })
        val loader = PathGroupLoader(service, { sort }, { Coordinate.zero })

        assertEquals(expected, ids(loader.load(null, 7)))
    }

    @Test
    fun `sorts search results`() = runBlocking {
        whenever(service.search("a", 7)).thenReturn(listOf(path(1, "A", 10f, 1.0), path(2, "AB", 20f, 2.0)))
        val loader = PathGroupLoader(service, { PathSortMethod.Longest })

        assertEquals("2 1", ids(loader.load("a", 7)))
    }

    private fun ids(paths: List<IPath>) = paths.joinToString(" ") { it.id.toString() }

    private fun path(id: Long, name: String, meters: Float, latitude: Double): Path {
        val style = PathStyle(LineStyle.Solid, PathPointColoringStyle.None, AppColor.Blue.color, true)
        val bounds = CoordinateBounds(latitude, 0.0, latitude, 0.0)
        return Path(id, name, style, PathMetadata(Distance.meters(meters), 2, null, bounds))
    }
}

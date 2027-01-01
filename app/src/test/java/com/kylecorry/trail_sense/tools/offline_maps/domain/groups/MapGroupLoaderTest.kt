package com.kylecorry.trail_sense.tools.offline_maps.domain.groups

import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.grouping.lists.GroupedList
import com.kylecorry.trail_sense.tools.offline_maps.domain.OfflineMap
import com.kylecorry.trail_sense.tools.offline_maps.domain.OfflineMapCatalogItem
import com.kylecorry.trail_sense.tools.offline_maps.domain.OfflineMapFile
import com.kylecorry.trail_sense.tools.offline_maps.domain.OfflineMapService
import com.kylecorry.trail_sense.tools.offline_maps.domain.sort.MapSortMethod
import com.kylecorry.trail_sense.tools.offline_maps.domain.trail_maps.TrailMap
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.time.Instant

class MapGroupLoaderTest {

    private val service = mock<OfflineMapService>()

    @ParameterizedTest
    @CsvSource(
        "MostRecent, 10 4 1 11",
        "Closest, 1 10 4 11",
        "Name, 4 1 11 10"
    )
    fun `sorts groups by their contents`(sort: MapSortMethod, expected: String) = runBlocking {
        val items = listOf(MapGroup(11, "C"), map(1, "B", 100, 1.0), MapGroup(10, "D"), map(4, "A", 200, 9.0))
        whenever(service.getMapList(7)).thenReturn(
            GroupedList(items, mapOf(10L to listOf(50L, 300L))) { (it as OfflineMap).createdOn!!.toEpochMilli() }
        )
        whenever(service.getChildGroupBounds(7)).thenReturn(mapOf(10L to listOf(null, bounds(5.0))))

        assertEquals(expected, ids(loader(sort).load(null, 7)))
    }

    @Test
    fun `prefers maps that contain the location`() = runBlocking {
        val containing = map(1, "A", 0, 0.0).copy(bounds = CoordinateBounds(3.0, 1.0, -1.0, -1.0))
        val closer = map(2, "B", 0, 0.5)
        val draft = map(3, "C", 0, 0.0).copy(bounds = null)
        whenever(service.search("a", 7)).thenReturn(listOf(draft, closer, containing))

        assertEquals("1 2 3", ids(loader(MapSortMethod.Closest).load("a", 7)))
    }

    private fun loader(sort: MapSortMethod) = MapGroupLoader(service, { sort }, { Coordinate.zero })

    private fun ids(maps: List<OfflineMapCatalogItem>) = maps.joinToString(" ") { it.id.toString() }

    private fun bounds(latitude: Double) = CoordinateBounds(latitude + 0.1, 0.1, latitude - 0.1, -0.1)

    private fun map(id: Long, name: String, createdOn: Long, latitude: Double) = TrailMap(
        id,
        name,
        listOf(OfflineMapFile("test.map", 0, TrailMap.FILE_ROLE_MAPSFORGE_MAP)),
        Instant.ofEpochMilli(createdOn),
        bounds(latitude),
        null,
        true
    )
}

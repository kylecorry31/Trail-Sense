package com.kylecorry.trail_sense.tools.offline_maps.domain.groups

import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.grouping.lists.GroupedList
import com.kylecorry.trail_sense.shared.grouping.persistence.ISearchableGroupLoader
import com.kylecorry.trail_sense.tools.offline_maps.domain.OfflineMap
import com.kylecorry.trail_sense.tools.offline_maps.domain.OfflineMapCatalogItem
import com.kylecorry.trail_sense.tools.offline_maps.domain.OfflineMapService
import com.kylecorry.trail_sense.tools.offline_maps.domain.sort.MapSortMethod
import com.kylecorry.trail_sense.tools.offline_maps.domain.sort.NameMapSortStrategy

class MapGroupLoader(
    private val mapService: OfflineMapService,
    private val sort: () -> MapSortMethod? = { null },
    private val location: () -> Coordinate = { Coordinate.zero }
) : ISearchableGroupLoader<OfflineMapCatalogItem> {

    override suspend fun getGroup(id: Long): OfflineMapCatalogItem? {
        return mapService.getGroup(id)
    }

    override suspend fun load(search: String?, group: Long?): List<OfflineMapCatalogItem> = onIO {
        val maps = if (search.isNullOrBlank()) {
            mapService.getMapList(group)
        } else {
            GroupedList<OfflineMapCatalogItem, Long>(mapService.search(search, group), emptyMap()) {
                (it as OfflineMap).createdOn?.toEpochMilli() ?: it.id
            }
        }

        when (sort()) {
            MapSortMethod.MostRecent -> maps.sortedByDescending { times -> times.maxOrNull() ?: 0L }
            MapSortMethod.Closest -> sortByDistance(maps.items, group)
            MapSortMethod.Name -> NameMapSortStrategy().sort(maps.items)
            null -> maps.items
        }
    }

    private suspend fun sortByDistance(
        maps: List<OfflineMapCatalogItem>,
        group: Long?
    ): List<OfflineMapCatalogItem> {
        val origin = location()
        val groupBounds = if (maps.any { it.isGroup }) mapService.getChildGroupBounds(group) else emptyMap()
        return GroupedList(maps, groupBounds) { (it as OfflineMap).bounds }.sortedBy { bounds ->
            bounds.minOfOrNull { getDistance(it, origin) } ?: Float.POSITIVE_INFINITY
        }
    }

    private fun getDistance(bounds: CoordinateBounds?, location: Coordinate): Float {
        bounds ?: return Float.MAX_VALUE
        val penalty = if (bounds.contains(location)) 0f else OFF_MAP_PENALTY
        return penalty + location.distanceTo(bounds.center)
    }

    companion object {
        private const val OFF_MAP_PENALTY = 100000f
    }
}

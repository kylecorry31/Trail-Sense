package com.kylecorry.trail_sense.tools.paths.infrastructure

import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.grouping.lists.GroupedList
import com.kylecorry.trail_sense.shared.grouping.persistence.ISearchableGroupLoader
import com.kylecorry.trail_sense.tools.paths.domain.IPath
import com.kylecorry.trail_sense.tools.paths.domain.IPathService
import com.kylecorry.trail_sense.tools.paths.domain.Path
import com.kylecorry.trail_sense.tools.paths.domain.PathSummary
import com.kylecorry.trail_sense.tools.paths.domain.pathsort.NamePathSortStrategy
import com.kylecorry.trail_sense.tools.paths.ui.PathSortMethod

class PathGroupLoader(
    private val pathService: IPathService,
    private val sort: () -> PathSortMethod? = { null },
    private val location: () -> Coordinate = { Coordinate.zero }
) : ISearchableGroupLoader<IPath> {

    override suspend fun load(search: String?, group: Long?): List<IPath> = onIO {
        val paths = if (search.isNullOrBlank()) {
            pathService.getPathList(group)
        } else {
            GroupedList<IPath, PathSummary>(pathService.search(search, group), emptyMap()) { PathSummary.from(it as Path) }
        }
        sortPaths(paths)
    }

    private suspend fun sortPaths(paths: GroupedList<IPath, PathSummary>): List<IPath> {
        return when (sort()) {
            PathSortMethod.MostRecent -> paths.sortedByDescending { group -> group.maxOfOrNull { it.id } ?: 0L }
            PathSortMethod.Longest -> paths.sortedByDescending { group ->
                group.maxOfOrNull { it.distanceMeters } ?: Float.NEGATIVE_INFINITY
            }

            PathSortMethod.Shortest -> paths.sortedBy { group ->
                group.minOfOrNull { it.distanceMeters } ?: Float.POSITIVE_INFINITY
            }

            PathSortMethod.Closest -> {
                val origin = location()
                paths.sortedBy { group ->
                    group.minOfOrNull { it.center.distanceTo(origin) } ?: Float.POSITIVE_INFINITY
                }
            }

            PathSortMethod.Name -> NamePathSortStrategy().sort(paths.items)
            null -> paths.items
        }
    }

    override suspend fun getGroup(id: Long): IPath? {
        return pathService.getGroup(id)
    }
}

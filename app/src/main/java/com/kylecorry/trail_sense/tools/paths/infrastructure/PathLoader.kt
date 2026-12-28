package com.kylecorry.trail_sense.tools.paths.infrastructure

import android.content.Context
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.trail_sense.shared.sensors.LocationSubsystem
import com.kylecorry.trail_sense.tools.paths.domain.IPathService
import com.kylecorry.trail_sense.tools.paths.domain.Path
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import com.kylecorry.trail_sense.tools.paths.domain.ShouldLoadPathSpecification
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant

class PathLoader(private val pathService: IPathService) {

    val points: MutableMap<Long, List<PathPoint>> = mutableMapOf()
    val pointsLock = Mutex()
    private val updateLock = Mutex()

    suspend fun getPointsWithBacktrack(context: Context): Map<Long, List<PathPoint>> = onIO {
        val currentBacktrackPathId = pathService.getBacktrackPathId()
        if (currentBacktrackPathId == null || !BacktrackScheduler.isOn(context)) {
            return@onIO pointsLock.withLock { points.toMap() }
        }

        val locationSubsystem = LocationSubsystem.getInstance(context)
        val location = locationSubsystem.location
        val altitude = locationSubsystem.elevation
        pointsLock.withLock {
            if (!points.containsKey(currentBacktrackPathId)) {
                return@onIO points.toMap()
            }
            val point = PathPoint(
                -1,
                currentBacktrackPathId,
                location,
                altitude.value,
                Instant.now()
            )

            points.mapValues { entry ->
                if (entry.key == currentBacktrackPathId) {
                    listOf(point) + entry.value
                } else {
                    entry.value
                }
            }
        }
    }

    suspend fun update(
        paths: List<Path>,
        load: CoordinateBounds,
        reload: Boolean = false
    ) = onIO {
        updateLock.withLock {
            val shouldLoad = ShouldLoadPathSpecification(load, pathService.getBacktrackPathId())
            val visibleIds = paths.filter { shouldLoad.isSatisfiedBy(it) }.map { it.id }.toSet()
            val toLoad = pointsLock.withLock {
                if (reload) visibleIds.toList() else visibleIds.filterNot { it in points }
            }
            val loaded = if (toLoad.isEmpty()) emptyMap() else {
                pathService.getWaypoints(toLoad).mapValues { it.value.sortedByDescending { point -> point.id } }
            }
            pointsLock.withLock {
                if (reload) points.clear() else points.keys.retainAll(visibleIds)
                points.putAll(loaded)
            }
        }
    }
}

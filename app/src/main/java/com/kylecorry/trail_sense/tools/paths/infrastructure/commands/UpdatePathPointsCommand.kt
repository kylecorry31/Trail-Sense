package com.kylecorry.trail_sense.tools.paths.infrastructure.commands

import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.trail_sense.shared.commands.generic.CoroutineValueCommand
import com.kylecorry.trail_sense.tools.paths.domain.IPathService
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import com.kylecorry.trail_sense.tools.paths.infrastructure.PathElevationLookup
import com.kylecorry.trail_sense.tools.paths.infrastructure.PathElevationPrefetcher

class UpdatePathPointsCommand(
    private val pathService: IPathService,
    private val pathId: Long,
    private val elevations: PathElevationLookup
) : CoroutineValueCommand<List<PathPoint>, Unit> {
    override suspend fun execute(value: List<PathPoint>) = onIO {
        val points = value.filter { PathElevationPrefetcher.isValid(it.coordinate) }.map {
            it.copy(elevation = it.elevation ?: elevations.getElevation(it.coordinate))
        }
        pathService.updateWaypoints(pathId, points)
    }
}

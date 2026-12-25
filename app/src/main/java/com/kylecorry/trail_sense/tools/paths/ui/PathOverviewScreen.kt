package com.kylecorry.trail_sense.tools.paths.ui

import com.kylecorry.sol.math.Range
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.DistanceUnits
import com.kylecorry.trail_sense.shared.extensions.range
import com.kylecorry.trail_sense.shared.toRelativeDistance
import com.kylecorry.trail_sense.tools.paths.domain.Path
import com.kylecorry.trail_sense.tools.paths.domain.PathDirection
import com.kylecorry.trail_sense.tools.paths.domain.PathDirectionRecommender
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import com.kylecorry.trail_sense.tools.paths.domain.hiking.HikingDifficulty
import com.kylecorry.trail_sense.tools.paths.domain.hiking.HikingService
import java.time.Duration

data class PathOverviewSettings(val units: DistanceUnits, val elevationSmoothing: Float)

data class PathOverviewScreen(
    val path: Path,
    val stats: PathStats,
    val canFollow: Boolean,
    val distance: Distance,
    val duration: Duration,
    val elevationGain: Distance,
    val elevationLoss: Distance,
    val elevationRange: Range<Distance>?
) {
    companion object {
        private val MINIMUM_RECORDED_DURATION = Duration.ofMinutes(1)

        /**
         * @param path the path, or null if it is still loading or was deleted
         */
        fun from(path: Path?, stats: PathStats, units: DistanceUnits): PathOverviewScreen? {
            path ?: return null
            return PathOverviewScreen(
                path,
                stats,
                canFollow = path.metadata.distance.value > 0f,
                distance = path.metadata.distance.convertTo(units).toRelativeDistance(),
                duration = path.metadata.getDuration()?.takeIf { it > MINIMUM_RECORDED_DURATION }
                    ?: stats.hikingDuration,
                elevationGain = stats.elevationGain.convertTo(units),
                elevationLoss = stats.elevationLoss.convertTo(units),
                elevationRange = stats.elevationRange?.let { Range(it.start.convertTo(units), it.end.convertTo(units)) }
            )
        }
    }
}

data class PathSelection(val screen: PathOverviewScreen, val point: PathPoint?) {
    companion object {
        fun from(screen: PathOverviewScreen?, selectedId: Long?): PathSelection? {
            screen ?: return null
            return PathSelection(screen, screen.stats.points.firstOrNull { it.id == selectedId })
        }
    }
}

/**
 * @param points the points with smoothed elevations and slopes, from newest to oldest
 */
data class PathStats(
    val points: List<PathPoint>,
    val hikingDuration: Duration = Duration.ZERO,
    val difficulty: HikingDifficulty = HikingDifficulty.Easy,
    val elevationGain: Distance = Distance.meters(0f),
    val elevationLoss: Distance = Distance.meters(0f),
    val elevationRange: Range<Distance>? = null
) {
    val lowestPoint: PathPoint?
        get() = points.filter { it.elevation != null }.minByOrNull { it.elevation!! }

    val highestPoint: PathPoint?
        get() = points.filter { it.elevation != null }.maxByOrNull { it.elevation!! }

    /**
     * @param location the user's location, or null if it isn't known
     */
    fun getRecommendedDirection(location: Coordinate?, isRecording: Boolean): PathDirection? {
        val start = points.lastOrNull()?.coordinate ?: return null
        val end = points.first().coordinate
        // WHY: A recording path ends at the user's location, so no GPS reading is needed
        val current = location ?: end.takeIf { isRecording } ?: return null
        return PathDirectionRecommender.recommend(start, end, current, isRecording)
    }

    companion object {
        val empty = PathStats(emptyList())

        fun from(waypoints: List<PathPoint>, elevationSmoothing: Float): PathStats {
            val path = withSlopes(HikingService.correctElevations(waypoints.sortedBy { it.id }, elevationSmoothing))
            val (loss, gain) = HikingService.getElevationLossGain(path)
            return PathStats(
                path.reversed(),
                HikingService.getHikingDuration(path),
                HikingService.getHikingDifficulty(path),
                gain,
                loss,
                path.mapNotNull { point -> point.elevation?.let { Distance.meters(it) } }.range()
            )
        }

        private fun withSlopes(path: List<PathPoint>): List<PathPoint> {
            val slopes = HikingService.getSlopes(path).map { it.third }
            if (slopes.isEmpty()) {
                return path
            }
            return path.zip(slopes + slopes.last()) { point, slope -> point.copy(slope = slope) }
        }
    }
}

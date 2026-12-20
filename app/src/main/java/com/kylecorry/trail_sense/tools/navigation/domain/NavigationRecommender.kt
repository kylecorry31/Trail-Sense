package com.kylecorry.trail_sense.tools.navigation.domain

import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.tools.beacons.domain.Beacon
import com.kylecorry.trail_sense.tools.navigation.domain.paths.RouteGeometry
import com.kylecorry.trail_sense.tools.paths.domain.Path
import com.kylecorry.trail_sense.tools.paths.domain.PathDirection
import com.kylecorry.trail_sense.tools.paths.domain.PathDirectionRecommender
import com.kylecorry.trail_sense.tools.paths.domain.PathOwner
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import java.time.Duration
import java.time.Instant

class NavigationRecommender {

    fun getNearbyBeacons(location: Coordinate, beacons: List<Beacon>, includeHidden: Boolean): List<Beacon> {
        return beacons
            .filter { (includeHidden || it.visible) && !it.temporary }
            .map { it to location.distanceTo(it.coordinate) }
            .filter { it.second <= NEARBY_DISTANCE_METERS }
            .sortedBy { it.second }
            .take(MAX_BEACONS)
            .map { it.first }
    }

    /**
     * @param recordingPathId the path Backtrack is recording, or null if it is off
     */
    fun getRecentBacktrackPath(paths: List<Path>, recordingPathId: Long?, now: Instant): Path? {
        val backtrackPaths = paths.filter { it.owner != PathOwner.User && canFollow(it) }
        val earliestEnd = now.minus(RECENT_BACKTRACK_AGE)
        return backtrackPaths.firstOrNull { it.id == recordingPathId }
            ?: backtrackPaths
                .filter { it.metadata.times?.end?.isAfter(earliestEnd) == true }
                .maxByOrNull { it.metadata.times!!.end }
    }

    /**
     * The paths which may be nearby, to limit the waypoints that need to be loaded
     */
    fun getNearbyPathCandidates(location: Coordinate, paths: List<Path>, includeHidden: Boolean): List<Path> {
        return paths.filter {
            val bounds = it.metadata.bounds
            val corner = Coordinate(bounds.north, bounds.east)
            val radius = bounds.center.distanceTo(corner)
            (includeHidden || it.style.visible) && !it.temporary && canFollow(it) &&
                    location.distanceTo(bounds.center) - radius <= NEARBY_DISTANCE_METERS
        }
    }

    /**
     * @return the closest paths with where the location is relative to them
     */
    fun getNearbyPaths(
        location: Coordinate,
        paths: List<Path>,
        waypoints: Map<Long, List<PathPoint>>
    ): List<Pair<Path, PathApproach>> {
        return paths
            .mapNotNull { path ->
                getPathApproach(location, waypoints[path.id].orEmpty())?.let { path to it }
            }
            .filter { it.second.distance <= NEARBY_DISTANCE_METERS }
            .sortedBy { it.second.distance }
            .take(MAX_PATHS)
    }

    /**
     * @return where the location is relative to the path, or null if the path has no length
     */
    fun getPathApproach(location: Coordinate, points: List<PathPoint>): PathApproach? {
        if (points.size < 2) return null
        val geometry = RouteGeometry(points.sortedBy { it.id }.map { it.coordinate })
        if (geometry.length == 0f) return null
        val closest = geometry.candidateSnaps(location).minBy { it.offset }
        return PathApproach(
            closest.offset,
            geometry.coordinateOf(closest),
            closest.distanceAlong,
            geometry.length
        )
    }

    /**
     * @return the direction the user most likely wants to follow, or null if neither is more likely
     */
    fun getPathDirection(location: Coordinate, points: List<PathPoint>, isRecording: Boolean): PathDirection? {
        val ordered = points.sortedBy { it.id }
        return PathDirectionRecommender.recommend(
            ordered.first().coordinate,
            ordered.last().coordinate,
            location,
            isRecording
        )
    }

    private fun canFollow(path: Path): Boolean {
        return path.metadata.distance.value > 0f
    }

    private companion object {
        const val NEARBY_DISTANCE_METERS = 5000f
        const val MAX_BEACONS = 3
        const val MAX_PATHS = 2
        val RECENT_BACKTRACK_AGE: Duration = Duration.ofHours(24)
    }
}

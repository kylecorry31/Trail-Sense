package com.kylecorry.trail_sense.tools.paths.infrastructure.persistence

import android.content.Context
import androidx.lifecycle.LiveData
import androidx.lifecycle.map
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.core.time.IZonedDateTimeProvider
import com.kylecorry.andromeda.core.time.SystemZonedDateTimeProvider
import com.kylecorry.andromeda.preferences.IPreferences
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.science.geography.Geography
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.Reading
import com.kylecorry.trail_sense.shared.grouping.count.GroupCounter
import com.kylecorry.trail_sense.shared.grouping.lists.GroupedList
import com.kylecorry.trail_sense.shared.grouping.persistence.GroupDeleter
import com.kylecorry.trail_sense.shared.grouping.persistence.GroupLoader
import com.kylecorry.trail_sense.shared.grouping.persistence.IGroupLoader
import com.kylecorry.trail_sense.shared.preferences.SessionStateSubsystem
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.tools.paths.domain.PathSummary
import com.kylecorry.trail_sense.tools.paths.infrastructure.PathsPreferences
import com.kylecorry.trail_sense.tools.paths.domain.IPath
import com.kylecorry.trail_sense.tools.paths.domain.IPathService
import com.kylecorry.trail_sense.tools.navigation.infrastructure.Navigator
import com.kylecorry.trail_sense.tools.paths.domain.Path
import com.kylecorry.trail_sense.tools.paths.domain.PathGroup
import com.kylecorry.trail_sense.tools.paths.domain.PathMetadata
import com.kylecorry.trail_sense.tools.paths.domain.PathOwner
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import com.kylecorry.trail_sense.tools.paths.domain.PathSimplificationQuality
import com.kylecorry.trail_sense.tools.paths.domain.PathSimplifier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant

class PathService(
    private val pathRepo: IPathRepo,
    private val waypointRepo: IWaypointRepo,
    private val pathPreferences: IPathPreferences,
    private val cache: IPreferences,
    private val session: IPreferences,
    private val time: IZonedDateTimeProvider = SystemZonedDateTimeProvider(),
    private val cancelPathNavigation: (pathId: Long) -> Unit = {
        DependencyRegistry.get<Navigator>().cancelPathNavigation(it)
    }
) : IPathService {

    private val activePathId by lazy { MutableStateFlow(cache.getLong(BACKTRACK_PATH_KEY)) }
    val backtrackPathIds: Flow<Long?> get() = activePathId

    private val backtrackLock = Mutex()
    private val waypointLock = Mutex()

    private val loaderWithoutCounts =
        GroupLoader(this::getGroupWithoutCount, this::getChildrenWithoutCounts)
    private val counter = GroupCounter(loaderWithoutCounts)
    private val loader = GroupLoader(this::getGroup, this::getChildren)
    val changeKey: Int
        get() = pathRepo.changeKey
    private val deleter = object : GroupDeleter<IPath>(loader) {
        override suspend fun deleteItems(items: List<IPath>) {
            items.forEach { deletePath(it as Path) }
        }

        override suspend fun deleteGroup(group: IPath) {
            pathRepo.deleteGroup(group as PathGroup)
        }
    }

    var backtrackStartedAutomatically: Boolean
        get() = session.getBoolean(AUTOMATED_BACKTRACK_KEY) == true
        set(value) {
            session.putBoolean(AUTOMATED_BACKTRACK_KEY, value)
        }

    override suspend fun addBacktrackPoint(point: PathPoint) {
        backtrackLock.withLock {
            val id = cache.getLong(BACKTRACK_PATH_KEY)
            val backtrackId = if (id == null || getPath(id) == null) {
                val newId = createBacktrackPath()
                cache.putLong(BACKTRACK_PATH_KEY, newId)
                activePathId.value = newId
                newId
            } else {
                id
            }

            addWaypoint(point.copy(pathId = backtrackId))
        }
    }

    override suspend fun endBacktrackPath() = onIO {
        backtrackLock.withLock {
            val path = cache.getLong(BACKTRACK_PATH_KEY)?.let { getPath(it) }
            if (path?.temporary == true && shouldKeepOnStop(path)) {
                addPath(path.copy(temporary = false))
            }
            cache.remove(BACKTRACK_PATH_KEY)
            activePathId.value = null
        }
    }

    private fun shouldKeepOnStop(path: Path): Boolean {
        return if (path.owner == PathOwner.AutomatedBacktrack) {
            pathPreferences.keepAutomatedBacktrackPathOnStop
        } else {
            pathPreferences.keepBacktrackPathOnStop
        }
    }

    override suspend fun getBacktrackPathId(): Long? = onIO {
        backtrackLock.withLock {
            cache.getLong(BACKTRACK_PATH_KEY)
        }
    }

    override fun loader(): IGroupLoader<IPath> {
        return loader
    }

    override suspend fun getPathList(groupId: Long?): GroupedList<IPath, PathSummary> {
        val children = getChildrenWithoutCounts(groupId)
        val summaries = if (children.any { it.isGroup }) pathRepo.getChildGroupSummaries(groupId) else emptyMap()
        val items = children.map {
            if (it is PathGroup) it.copy(count = summaries[it.id].orEmpty().size) else it
        }
        return GroupedList(items, summaries) { PathSummary.from(it as Path) }
    }

    override suspend fun search(nameFilter: String, groupFilter: Long?): List<Path> {
        return pathRepo.getNestedPaths(groupFilter)
            .filter { it.name?.contains(nameFilter, ignoreCase = true) == true }
    }

    override fun getPaths(): Flow<List<Path>> {
        return pathRepo.getPaths()
    }

    override suspend fun getPath(id: Long): Path? {
        return pathRepo.get(id)
    }

    override suspend fun getGroup(id: Long?): PathGroup? {
        return getGroupWithoutCount(id)?.copy(count = counter.count(id))
    }

    private suspend fun getGroupWithoutCount(id: Long?): PathGroup? {
        id ?: return null
        return pathRepo.getGroup(id)
    }

    private suspend fun getChildren(groupId: Long?): List<IPath> {
        return getChildrenWithoutCounts(groupId).map {
            if (it is PathGroup) it.copy(count = counter.count(it.id)) else it
        }
    }

    private suspend fun getChildrenWithoutCounts(groupId: Long?): List<IPath> {
        return pathRepo.getPathsWithParent(groupId) + pathRepo.getGroupsWithParent(groupId)
    }

    override fun getLivePath(id: Long): LiveData<Path?> {
        return pathRepo.getLive(id)
    }

    override suspend fun addPath(path: Path): Long {
        return pathRepo.add(path)
    }

    override suspend fun addGroup(group: PathGroup): Long {
        return pathRepo.addGroup(group)
    }

    override suspend fun deletePath(path: Path) {
        backtrackLock.withLock {
            stopBacktrackingTo(path.id)
        }
        deletePathContents(path)
    }

    // WHY: Callers must hold the backtrack lock
    private fun stopBacktrackingTo(pathId: Long) {
        if (cache.getLong(BACKTRACK_PATH_KEY) == pathId) {
            cache.remove(BACKTRACK_PATH_KEY)
            activePathId.value = null
        }
    }

    private suspend fun deletePathContents(path: Path) {
        cancelPathNavigation(path.id)
        waypointRepo.deleteInPath(path.id)
        pathRepo.delete(path)
    }

    override suspend fun deleteGroup(group: PathGroup) {
        deleter.delete(group)
    }

    override suspend fun mergePaths(startPathId: Long, endPathId: Long): Long = backtrackLock.withLock {
        val start = getPath(startPathId) ?: return 0L
        val end = getPath(endPathId) ?: return 0L
        val backtrackId = cache.getLong(BACKTRACK_PATH_KEY)
        val activePath = listOf(start, end).firstOrNull { it.id == backtrackId }
        val owner = activePath?.owner ?: PathOwner.User
        val style = start.style
        val name = start.name ?: end.name
        val parentId = start.parentId
        val startPoints = getWaypoints(startPathId)
        val endPoints = getWaypoints(endPathId)

        val newPathId =
            addPath(getEmptyPath(false).copy(name = name, style = style, parentId = parentId, owner = owner))

        val allPoints = (startPoints + endPoints).map {
            it.copy(id = 0)
        }
        addWaypointsToPath(allPoints, newPathId)

        if (activePath != null) {
            cache.putLong(BACKTRACK_PATH_KEY, newPathId)
            activePathId.value = newPathId
        }

        deletePathContents(start)
        deletePathContents(end)
        newPathId
    }

    override suspend fun simplifyPath(path: Long, quality: PathSimplificationQuality): Int {
        val points = getWaypoints(path).sortedBy { it.id }
        val toKeep = PathSimplifier.simplify(points, quality).toSet()
        val toDelete = points.filter { it !in toKeep }

        waypointLock.withLock {
            waypointRepo.deleteAll(toDelete)
            updatePathMetadata(path)
        }
        return toDelete.size
    }

    override suspend fun getWaypoints(paths: List<Long>?): Map<Long, List<PathPoint>> {
        if (paths?.isEmpty() == true) {
            return mapOf()
        }

        val points = if (paths != null) {
            waypointRepo.getAllInPaths(paths)
        } else {
            waypointRepo.getAll()
        }
        return points.groupBy { it.pathId }
    }

    override suspend fun getWaypoints(path: Long): List<PathPoint> {
        return waypointRepo.getAllInPaths(listOf(path))
    }

    override suspend fun getLastWaypoint(path: Long): PathPoint? {
        return waypointRepo.getLastInPath(path)
    }

    override suspend fun getMostRecentPathIdWithElevationChange(minChange: Float): Long? {
        return waypointRepo.getMostRecentPathIdWithElevationChange(minChange)
    }

    override fun getWaypointsLive(path: Long): LiveData<List<PathPoint>> {
        return waypointRepo.getAllInPathLive(path)
    }

    override suspend fun getWaypointsWithCellSignal(): List<PathPoint> {
        return waypointRepo.getAllWithCellSignal()
    }

    override suspend fun addWaypointsToPath(points: List<PathPoint>, pathId: Long) {
        waypointLock.withLock {
            waypointRepo.addAll(points.map { it.copy(pathId = pathId) })
            updatePathMetadata(pathId)
        }
    }

    override suspend fun updateWaypointElevations(path: Long, elevations: Map<Long, Float>) {
        waypointLock.withLock {
            val updated = waypointRepo.getAllInPaths(listOf(path)).mapNotNull { point ->
                elevations[point.id]?.let { point.copy(elevation = it) }
            }
            waypointRepo.addAll(updated)
        }
    }

    override suspend fun addWaypoint(point: PathPoint): Long {
        waypointLock.withLock {
            if (point.id != 0L) {
                val ret = waypointRepo.add(point)
                updatePathMetadata(point.pathId)
                return ret
            }

            val path = getPath(point.pathId)
            val previous = path?.let { waypointRepo.getLastInPath(it.id) }
            val canAppend =
                path != null && waypointRepo.getCountInPath(path.id) == path.metadata.waypoints
            val ret = waypointRepo.add(point)
            if (path != null && canAppend) {
                appendToPathMetadata(path, previous, point)
            } else if (path != null) {
                updatePathMetadata(path.id)
            }
            return ret
        }
    }

    override suspend fun deleteWaypoint(point: PathPoint) {
        waypointLock.withLock {
            waypointRepo.delete(point)
            updatePathMetadata(point.pathId)
        }
    }

    override fun getRecentAltitudesLive(since: Instant): LiveData<List<Reading<Float>>> {
        val recent = waypointRepo.getAllLive(since)
        return recent.map {
            it.filter { point -> point.elevation != null && point.time != null }
                .map { point -> Reading(point.elevation!!, point.time!!) }
        }
    }

    override suspend fun clean() {
        val paths = pathRepo.getAll().filter { it.temporary }
        for (path in paths) {
            deleteOldWaypoints(path.id)
        }
    }

    private suspend fun deleteOldWaypoints(pathId: Long) {
        val isEmpty = backtrackLock.withLock {
            val isEmpty = waypointLock.withLock {
                waypointRepo.deleteOlderInPath(
                    pathId,
                    time.getTime().toInstant().minus(pathPreferences.backtrackHistory)
                )
                updatePathMetadata(pathId)
                waypointRepo.getCountInPath(pathId) == 0
            }
            if (isEmpty) {
                stopBacktrackingTo(pathId)
            }
            isEmpty
        }

        if (isEmpty) {
            getPath(pathId)?.let { deletePathContents(it) }
        }
    }

    private suspend fun updatePathMetadata(pathId: Long) {
        val path = getPath(pathId) ?: return
        val points = waypointRepo.getAllInPaths(listOf(pathId)).sortedBy { it.id }

        val coords = points.map { it.coordinate }
        val start = points.firstOrNull()?.time
        val end = points.lastOrNull()?.time
        val metadata = PathMetadata(
            Geography.getPathDistance(coords),
            points.size,
            if (start != null && end != null) Range(start, end) else null,
            Geography.getBounds(coords)
        )

        addPath(path.copy(metadata = metadata))
    }

    private suspend fun appendToPathMetadata(path: Path, previous: PathPoint?, point: PathPoint) {
        val metadata = path.metadata
        if (previous == null || metadata.waypoints == 0) {
            updatePathMetadata(path.id)
            return
        }

        if (metadata.times == null && previous.time == null && point.time != null) {
            updatePathMetadata(path.id)
            return
        }

        val distance = metadata.distance.meters().value +
                previous.coordinate.distanceTo(point.coordinate)
        val duration = if (metadata.times != null && point.time != null) {
            Range(metadata.times.start, point.time)
        } else {
            null
        }
        // WHY: Using the first point keeps the bounds consistent at the anti-meridian
        val first = waypointRepo.getFirstInPath(path.id) ?: previous
        val bounds = Geography.getBounds(
            listOf(
                first.coordinate,
                metadata.bounds.northWest,
                metadata.bounds.southEast,
                point.coordinate
            )
        )

        addPath(
            path.copy(
                metadata = PathMetadata(
                    Distance.meters(distance),
                    metadata.waypoints + 1,
                    duration,
                    bounds
                )
            )
        )
    }

    private suspend fun createBacktrackPath(): Long {
        val owner = if (backtrackStartedAutomatically) {
            PathOwner.AutomatedBacktrack
        } else {
            PathOwner.Backtrack
        }
        val path = getEmptyPath(true).copy(owner = owner)
        return addPath(path)
    }

    private fun getEmptyPath(temporary: Boolean = false): Path {
        return Path(
            0,
            null,
            pathPreferences.defaultPathStyle,
            PathMetadata.empty,
            temporary = temporary
        )
    }

    companion object {
        private const val AUTOMATED_BACKTRACK_KEY = "backtrack_started_automatically"
        private const val BACKTRACK_PATH_KEY = "last_backtrack_path_id"
        private var instance: PathService? = null

        @Synchronized
        fun getInstance(context: Context): PathService {
            val appContext = context.applicationContext
            if (instance == null) {
                instance = PathService(
                    PathRepo.getInstance(appContext),
                    WaypointRepo.getInstance(appContext),
                    PathsPreferences(appContext),
                    PreferencesSubsystem.getInstance(appContext).preferences,
                    SessionStateSubsystem.getInstance(appContext).preferences
                )
            }
            return instance!!
        }
    }
}

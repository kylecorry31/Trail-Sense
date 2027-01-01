package com.kylecorry.trail_sense.tools.paths.infrastructure.persistence

import androidx.lifecycle.LiveData
import com.kylecorry.andromeda.core.time.IZonedDateTimeProvider
import com.kylecorry.lynx.anyBoolean
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyLong
import com.kylecorry.lynx.anyOf
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.anyWeighted
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.system
import com.kylecorry.lynx.value
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.settings.migrations.InMemoryPreferences
import com.kylecorry.trail_sense.tools.paths.domain.Path
import com.kylecorry.trail_sense.tools.paths.domain.PathGroup
import com.kylecorry.trail_sense.tools.paths.domain.PathOwner
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import com.kylecorry.trail_sense.tools.paths.domain.PathStyle
import com.kylecorry.trail_sense.tools.paths.domain.PathSummary
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test

/**
 * Recording a backtrack path, which is how a hiker finds their way back.
 * Generated: random sequences of recording points, stopping, deleting and merging paths, expiring old
 * history and time passing, with either "keep on stop" setting. The real PathService runs on in-memory
 * repositories and is compared to a simple model after every step.
 */
class BacktrackPropertyTest {

    private val history = Duration.ofMinutes(60)

    private sealed interface Operation {
        data class Record(val isAutomatic: Boolean) : Operation
        data object Stop : Operation
        data class Delete(val path: Int) : Operation
        data class Merge(val first: Int, val second: Int) : Operation
        data class Wait(val minutes: Long) : Operation
        data object ExpireOldPoints : Operation
    }

    // Recording is the most common, so there are paths to work with
    private fun anyOperation() = anyWeighted(
        4 to anyValue { Operation.Record(anyBoolean().value) },
        1 to anyOf(Operation.Stop),
        1 to anyValue { Operation.Delete(anyInt(0, 5).value) },
        1 to anyValue { Operation.Merge(anyInt(0, 5).value, anyInt(0, 5).value) },
        2 to anyValue { Operation.Wait(anyLong(1L, 90L).value) },
        1 to anyOf(Operation.ExpireOldPoints)
    )

    /** A recorded point, identified by the order it was recorded in */
    private data class Point(val number: Int, val time: Instant)

    private data class ModelPath(val points: List<Point>, val isTemporary: Boolean, val owner: PathOwner)

    /** What should be saved after each operation */
    private class Model(val keepManual: Boolean, val keepAutomatic: Boolean) {
        val paths = mutableListOf<ModelPath>()

        /** The path being recorded */
        var current: ModelPath? = null
        var now: Instant = Instant.parse("2026-06-01T00:00:00Z")
        var nextNumber = 1

        fun replace(old: ModelPath, new: ModelPath?) {
            val index = paths.indexOfFirst { it === old }
            if (new == null) paths.removeAt(index) else paths[index] = new
            if (current === old) current = new
        }
    }

    private class FakePathRepo : IPathRepo {
        val paths = mutableMapOf<Long, Path>()
        private var nextId = 1L
        override val changeKey = 0

        override suspend fun add(value: Path): Long {
            val id = if (value.id == 0L) nextId++ else value.id
            paths[id] = value.copy(id = id)
            return id
        }

        override suspend fun delete(value: Path) {
            paths.remove(value.id)
        }

        override suspend fun get(id: Long) = paths[id]
        override suspend fun getAll() = paths.values.toList()

        override fun getLive(id: Long): LiveData<Path?> = error("Not used")
        override fun getPaths(): Flow<List<Path>> = error("Not used")
        override suspend fun getPathsWithParent(parent: Long?): List<Path> = error("Not used")
        override suspend fun getNestedPaths(parent: Long?): List<Path> = error("Not used")
        override suspend fun getChildGroupSummaries(parent: Long?): Map<Long, List<PathSummary>> =
            error("Not used")

        override suspend fun addGroup(group: PathGroup): Long = error("Not used")
        override suspend fun deleteGroup(group: PathGroup): Unit = error("Not used")
        override suspend fun getGroupsWithParent(parent: Long?): List<PathGroup> = error("Not used")
        override suspend fun getGroup(id: Long): PathGroup? = error("Not used")
    }

    private class FakeWaypointRepo : IWaypointRepo {
        val points = mutableMapOf<Long, PathPoint>()
        private var nextId = 1L

        fun inPath(pathId: Long) = points.values.filter { it.pathId == pathId }.sortedBy { it.id }

        override suspend fun add(value: PathPoint): Long {
            val id = if (value.id == 0L) nextId++ else value.id
            points[id] = value.copy(id = id)
            return id
        }

        override suspend fun addAll(value: List<PathPoint>) = value.forEach { add(it) }
        override suspend fun delete(value: PathPoint) {
            points.remove(value.id)
        }

        override suspend fun deleteAll(value: List<PathPoint>) = value.forEach { delete(it) }
        override suspend fun deleteInPath(pathId: Long) = deleteAll(inPath(pathId))
        override suspend fun deleteOlderInPath(pathId: Long, time: Instant) =
            deleteAll(inPath(pathId).filter { it.time!! < time })

        override suspend fun getAllInPaths(pathIds: List<Long>) = pathIds.flatMap { inPath(it) }
        override suspend fun getFirstInPath(pathId: Long) = inPath(pathId).firstOrNull()
        override suspend fun getLastInPath(pathId: Long) = inPath(pathId).lastOrNull()
        override suspend fun getCountInPath(pathId: Long) = inPath(pathId).size

        override suspend fun getAll(): List<PathPoint> = error("Not used")
        override fun getAllLive(since: Instant?): LiveData<List<PathPoint>> = error("Not used")
        override fun getAllInPathLive(pathId: Long): LiveData<List<PathPoint>> = error("Not used")
        override suspend fun getMostRecentPathIdWithElevationChange(minChange: Float): Long? = error("Not used")
        override suspend fun getAllWithCellSignal(): List<PathPoint> = error("Not used")
    }

    /** The real service, with in-memory storage and a clock the test controls */
    private class App(model: Model, history: Duration) {
        val paths = FakePathRepo()
        val waypoints = FakeWaypointRepo()

        private val preferences = object : IPathPreferences {
            override val defaultPathStyle = PathStyle.default()
            override val backtrackHistory = history
            override val keepBacktrackPathOnStop = model.keepManual
            override val keepAutomatedBacktrackPathOnStop = model.keepAutomatic
            override val simplifyPathOnImport = false
            override val useFastPathRendering = false
            override val elevationSmoothing = 0f
        }
        private val clock = object : IZonedDateTimeProvider {
            override fun getTime(): ZonedDateTime = ZonedDateTime.ofInstant(model.now, ZoneId.of("UTC"))
        }
        val service = PathService(
            paths,
            waypoints,
            preferences,
            InMemoryPreferences(),
            InMemoryPreferences(),
            clock,
            cancelPathNavigation = {}
        )

        // Each point has its own latitude, which records its number
        fun location(number: Int) = Coordinate(number * 0.001, 0.0)

        fun number(point: PathPoint) = (point.coordinate.latitude / 0.001).roundToInt()

        fun idOf(path: ModelPath): Long {
            return waypoints.points.values.first { number(it) == path.points.first().number }.pathId
        }
    }

    private suspend fun apply(operation: Operation, model: Model, app: App) {
        when (operation) {
            is Operation.Record -> {
                val point = Point(model.nextNumber++, model.now)
                app.service.backtrackStartedAutomatically = operation.isAutomatic
                app.service.addBacktrackPoint(
                    PathPoint(0, 0, app.location(point.number), time = point.time)
                )
                val current = model.current
                if (current == null) {
                    val owner =
                        if (operation.isAutomatic) PathOwner.AutomatedBacktrack else PathOwner.Backtrack
                    model.current = ModelPath(listOf(point), true, owner).also { model.paths.add(it) }
                } else {
                    model.replace(current, current.copy(points = current.points + point))
                }
            }

            Operation.Stop -> {
                app.service.endBacktrackPath()
                val current = model.current ?: return
                val keep =
                    if (current.owner == PathOwner.AutomatedBacktrack) model.keepAutomatic else model.keepManual
                if (keep) model.replace(current, current.copy(isTemporary = false))
                model.current = null
            }

            is Operation.Delete -> {
                val path = model.paths.getOrNull(operation.path) ?: return
                val id = app.idOf(path)
                app.service.deletePath(app.paths.paths.getValue(id))
                model.replace(path, null)
            }

            is Operation.Merge -> {
                val first = model.paths.getOrNull(operation.first) ?: return
                val second = model.paths.getOrNull(operation.second) ?: return
                if (first === second) return
                app.service.mergePaths(app.idOf(first), app.idOf(second))
                val active = listOf(first, second).firstOrNull { it === model.current }
                val merged =
                    ModelPath(first.points + second.points, false, active?.owner ?: PathOwner.User)
                model.paths.removeAll { it === first || it === second }
                model.paths.add(merged)
                if (active != null) model.current = merged
            }

            is Operation.Wait -> model.now = model.now.plus(Duration.ofMinutes(operation.minutes))

            Operation.ExpireOldPoints -> {
                app.service.clean()
                val cutoff = model.now.minus(history)
                model.paths.filter { it.isTemporary }.forEach { path ->
                    val remaining = path.points.filter { it.time >= cutoff }
                    model.replace(path, if (remaining.isEmpty()) null else path.copy(points = remaining))
                }
            }
        }
    }

    /** The expected state and the real app, which always start with the same settings */
    private class Scenario(val model: Model, val app: App)

    /** Runs random operations with each combination of settings, checking the rule after each one */
    private fun checkAfterEveryOperation(isValid: suspend (Model, App) -> Boolean) {
        for (keepManual in listOf(false, true)) {
            for (keepAutomatic in listOf(false, true)) {
                checkThat(system { scenario(keepManual, keepAutomatic) })
                    .underRandomOperations(anyOperation())
                    .satisfies { scenario, operation ->
                        runBlocking {
                            apply(operation, scenario.model, scenario.app)
                            isValid(scenario.model, scenario.app)
                        }
                    }
            }
        }
    }

    private fun scenario(keepManual: Boolean, keepAutomatic: Boolean): Scenario {
        val model = Model(keepManual, keepAutomatic)
        return Scenario(model, App(model, history))
    }

    // Order does not matter between paths, but it does between the points of a path
    private fun <T> List<List<T>>.inAnyOrder() = map { it.toString() }.sorted()

    @Test
    fun `recorded points are only lost when deleted or expired`() {
        checkAfterEveryOperation { model, app ->
            val expected = model.paths.map { path -> path.points.map { it.number } }
            val saved = app.waypoints.points.values.groupBy { it.pathId }.values
                .map { points -> points.sortedBy { it.id }.map { app.number(it) } }
            saved.inAnyOrder() == expected.inAnyOrder()
        }
    }

    @Test
    fun `recording follows a merge and ends when its path is stopped, deleted or emptied`() {
        checkAfterEveryOperation { model, app ->
            app.service.getBacktrackPathId() == model.current?.let { app.idOf(it) }
        }
    }

    @Test
    fun `a path is temporary until it is kept and remembers who started it`() {
        checkAfterEveryOperation { model, app ->
            model.paths.all {
                val saved = app.paths.paths.getValue(app.idOf(it))
                saved.temporary == it.isTemporary && saved.owner == it.owner
            }
        }
    }

    @Test
    fun `every saved path has points and counts them correctly`() {
        checkAfterEveryOperation { _, app ->
            app.paths.paths.values.all {
                val count = app.waypoints.inPath(it.id).size
                count > 0 && it.metadata.waypoints == count
            }
        }
    }
}

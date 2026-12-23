package com.kylecorry.trail_sense.tools.paths.infrastructure.persistence

import androidx.lifecycle.LiveData
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import java.time.Instant

interface IWaypointRepo {
    suspend fun add(value: PathPoint): Long

    suspend fun delete(value: PathPoint)

    suspend fun addAll(value: List<PathPoint>)

    suspend fun deleteAll(value: List<PathPoint>)

    /**
     * Saves the points in the given order. Points after the first new point (id 0) get new ids.
     */
    suspend fun saveInOrder(value: List<PathPoint>)

    suspend fun deleteInPath(pathId: Long)

    suspend fun deleteOlderInPath(pathId: Long, time: Instant)

    suspend fun getAll(): List<PathPoint>

    fun getAllLive(since: Instant? = null): LiveData<List<PathPoint>>

    suspend fun getAllInPaths(pathIds: List<Long>): List<PathPoint>

    fun getAllInPathLive(pathId: Long): LiveData<List<PathPoint>>

    suspend fun getFirstInPath(pathId: Long): PathPoint?

    suspend fun getLastInPath(pathId: Long): PathPoint?

    suspend fun getCountInPath(pathId: Long): Int

    suspend fun getMostRecentPathIdWithElevationChange(minChange: Float): Long?

    suspend fun getAllWithCellSignal(): List<PathPoint>
}

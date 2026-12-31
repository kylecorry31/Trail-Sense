package com.kylecorry.trail_sense.tools.paths.infrastructure.persistence

import androidx.lifecycle.LiveData
import com.kylecorry.trail_sense.tools.paths.domain.Path
import kotlinx.coroutines.flow.Flow

interface IPathRepo : IPathGroupRepo {
    val changeKey: Int

    suspend fun add(value: Path): Long

    suspend fun delete(value: Path)

    suspend fun get(id: Long): Path?

    fun getLive(id: Long): LiveData<Path?>

    suspend fun getAll(): List<Path>

    fun getPaths(): Flow<List<Path>>

    suspend fun getPathsWithParent(parent: Long?): List<Path>

    suspend fun getNestedPaths(parent: Long?): List<Path>
}

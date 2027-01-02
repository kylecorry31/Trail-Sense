package com.kylecorry.trail_sense.tools.paths.infrastructure.persistence

import com.kylecorry.trail_sense.tools.paths.domain.PathGroup
import com.kylecorry.trail_sense.tools.paths.domain.PathSummary

interface IPathGroupRepo {
    suspend fun getChildGroupSummaries(parent: Long?): Map<Long, List<PathSummary>>

    suspend fun addGroup(group: PathGroup): Long

    suspend fun deleteGroup(group: PathGroup)

    suspend fun getGroupsWithParent(parent: Long?): List<PathGroup>

    suspend fun getGroup(id: Long): PathGroup?
}

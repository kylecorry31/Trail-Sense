package com.kylecorry.trail_sense.tools.paths.infrastructure.persistence

import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.trail_sense.tools.paths.domain.PathSummary

data class GroupedPathEntity(
    val groupId: Long,
    val id: Long,
    val distance: Float,
    val north: Double,
    val east: Double,
    val south: Double,
    val west: Double
) {
    fun toSummary(): PathSummary {
        return PathSummary(id, distance, CoordinateBounds(north, east, south, west).center)
    }
}

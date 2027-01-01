package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.trail_maps.persistence

import com.kylecorry.sol.science.geology.CoordinateBounds

data class GroupedTrailMapBounds(
    val groupId: Long,
    val north: Double?,
    val east: Double?,
    val south: Double?,
    val west: Double?
) {
    fun toBounds(): CoordinateBounds? {
        return CoordinateBounds(
            north ?: return null,
            east ?: return null,
            south ?: return null,
            west ?: return null
        )
    }
}

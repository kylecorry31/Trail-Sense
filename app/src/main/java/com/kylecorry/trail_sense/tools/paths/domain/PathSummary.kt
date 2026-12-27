package com.kylecorry.trail_sense.tools.paths.domain

import com.kylecorry.sol.units.Coordinate

data class PathSummary(val id: Long, val distanceMeters: Float, val center: Coordinate) {
    companion object {
        fun from(path: Path): PathSummary {
            return PathSummary(path.id, path.metadata.distance.meters().value, path.metadata.bounds.center)
        }
    }
}

package com.kylecorry.trail_sense.tools.paths.infrastructure

import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.dem.DEM

class PathElevationLookup(
    private val knownElevations: Map<Coordinate, Float> = emptyMap(),
    private val shouldSkip: () -> Boolean = { false }
) {
    suspend fun getElevation(location: Coordinate): Float? {
        return knownElevations[location]
            ?: if (shouldSkip()) null else DEM.getElevation(location).takeIf { it.hasData }?.elevation
    }
}

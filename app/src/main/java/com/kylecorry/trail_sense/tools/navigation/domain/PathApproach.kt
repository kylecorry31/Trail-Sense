package com.kylecorry.trail_sense.tools.navigation.domain

import com.kylecorry.sol.units.Coordinate

/**
 * @param distance meters from the location to the closest point on the path
 * @param distanceAlong meters from the start of the path to the closest point
 * @param length meters from the start of the path to the end
 */
data class PathApproach(
    val distance: Float,
    val closestPoint: Coordinate,
    val distanceAlong: Float,
    val length: Float
)

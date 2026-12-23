package com.kylecorry.trail_sense.tools.navigation.domain.guidance

import com.kylecorry.sol.units.Bearing
import com.kylecorry.sol.units.Distance

/**
 * @param onTrack whether the user is well within the off track distance of the route
 * @param offTrack whether the user is off track even if the location is as inaccurate as reported. Both this and
 * [onTrack] are false when the user is in between, or when there is no route.
 */
data class Guidance(
    val targetBearing: Bearing,
    val remainingDistance: Distance? = null,
    val traveledDistance: Distance? = null,
    val offRouteDistance: Distance? = null,
    val remainingElevationGain: Distance? = null,
    val remainingElevationLoss: Distance? = null,
    val progress: Float? = null,
    val arrived: Boolean = false,
    val onTrack: Boolean = false,
    val offTrack: Boolean = false
)

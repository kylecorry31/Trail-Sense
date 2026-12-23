package com.kylecorry.trail_sense.tools.navigation.domain.guidance

import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance

data class GuidanceInput(
    val location: Coordinate,
    val elevation: Distance,
    val declination: Float,
    val useTrueNorth: Boolean,
    val arrivalDistance: Distance,
    val offTrackDistance: Distance,
    val locationAccuracy: Distance? = null
) {

    fun hasArrived(remainingDistance: Distance): Boolean {
        return remainingDistance.meters().value <= arrivalDistance.meters().value
    }

    fun isOnTrack(offRouteDistance: Distance): Boolean {
        return offRouteDistance.meters().value <= offTrackDistance.meters().value * ON_TRACK_FRACTION
    }

    fun isOffTrack(offRouteDistance: Distance): Boolean {
        val accuracy = locationAccuracy?.meters()?.value ?: 0f
        return offRouteDistance.meters().value - accuracy > offTrackDistance.meters().value
    }

    private companion object {
        // WHY: Being well below the off track distance keeps GPS noise near it from repeating the alert
        const val ON_TRACK_FRACTION = 0.5f
    }
}

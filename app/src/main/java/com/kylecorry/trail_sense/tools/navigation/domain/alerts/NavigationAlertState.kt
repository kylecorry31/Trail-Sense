package com.kylecorry.trail_sense.tools.navigation.domain.alerts

import com.kylecorry.trail_sense.tools.navigation.domain.guidance.Guidance

data class NavigationAlertState(
    val hasArrived: Boolean = false,
    val trackStatus: TrackStatus = TrackStatus.NotJoined
) {

    fun update(guidance: Guidance): NavigationAlertState {
        return when {
            hasArrived -> this
            guidance.arrived -> NavigationAlertState(true, TrackStatus.OnTrack)
            guidance.onTrack -> copy(trackStatus = TrackStatus.OnTrack)
            trackStatus == TrackStatus.OnTrack && guidance.offTrack -> copy(trackStatus = TrackStatus.OffTrack)

            else -> this
        }
    }
}

enum class TrackStatus(val id: Int) {
    NotJoined(0),
    OnTrack(1),
    OffTrack(2)
}

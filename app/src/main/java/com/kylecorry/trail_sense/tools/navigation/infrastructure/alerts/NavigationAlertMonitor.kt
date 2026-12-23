package com.kylecorry.trail_sense.tools.navigation.infrastructure.alerts

import android.content.Context
import com.kylecorry.andromeda.preferences.IPreferences
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.events.IEventSubscriber
import com.kylecorry.trail_sense.shared.preferences.SessionStateSubsystem
import com.kylecorry.trail_sense.tools.navigation.NavigationToolRegistration
import com.kylecorry.trail_sense.tools.navigation.domain.Destination
import com.kylecorry.trail_sense.tools.navigation.domain.alerts.NavigationAlertState
import com.kylecorry.trail_sense.tools.navigation.domain.alerts.TrackStatus
import com.kylecorry.trail_sense.tools.navigation.domain.guidance.Guidance
import com.kylecorry.trail_sense.tools.navigation.infrastructure.Navigator
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolEventSubscriber
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class NavigationAlertMonitor internal constructor(
    private val sessionState: IPreferences,
    private val alerter: NavigationAlerter,
    private val getDestination: suspend () -> Destination?,
    private val getGuidance: (Destination) -> Guidance,
    events: IEventSubscriber
) {

    private constructor(context: Context) : this(
        getAppService<SessionStateSubsystem>().preferences,
        NavigationAlerter(context),
        { getAppService<Navigator>().getDestination() },
        { getAppService<Navigator>().getCurrentGuidance(it) },
        ToolEventSubscriber
    )

    private val lock = Mutex()

    private var state: NavigationAlertState
        get() = NavigationAlertState(
            sessionState.getBoolean(ARRIVED_KEY) ?: false,
            TrackStatus.entries.firstOrNull { it.id == sessionState.getInt(TRACK_STATUS_KEY) } ?: TrackStatus.NotJoined
        )
        set(value) {
            sessionState.putBoolean(ARRIVED_KEY, value.hasArrived)
            sessionState.putInt(TRACK_STATUS_KEY, value.trackStatus.id)
        }

    init {
        events.subscribe(NavigationToolRegistration.BROADCAST_NAVIGATION_STARTED) { reset() }
        events.subscribe(NavigationToolRegistration.BROADCAST_NAVIGATION_STOPPED) { reset() }
        events.subscribe(NavigationToolRegistration.BROADCAST_GUIDANCE_CHANGED) { onGuidanceChanged() }
    }

    private suspend fun reset() = lock.withLock {
        state = NavigationAlertState()
        alerter.dismissArrived()
        alerter.dismissOffTrack()
    }

    private suspend fun onGuidanceChanged() = lock.withLock {
        val destination = getDestination() ?: return@withLock
        val guidance = getGuidance(destination)
        val previous = state
        val current = previous.update(guidance)
        if (current == previous) return@withLock

        state = current
        if (current.hasArrived && !previous.hasArrived) {
            alerter.alertArrived(destination)
        }
        if (current.trackStatus == TrackStatus.OffTrack) {
            alerter.alertOffTrack(destination, guidance)
        } else if (previous.trackStatus == TrackStatus.OffTrack) {
            alerter.dismissOffTrack()
        }
    }

    companion object {
        private const val ARRIVED_KEY = "navigation_alert_arrived"
        private const val TRACK_STATUS_KEY = "navigation_alert_track_status"

        private var instance: NavigationAlertMonitor? = null

        @Synchronized
        fun getInstance(context: Context): NavigationAlertMonitor {
            return instance ?: NavigationAlertMonitor(context.applicationContext).also { instance = it }
        }
    }
}

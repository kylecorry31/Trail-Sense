package com.kylecorry.trail_sense.tools.navigation.infrastructure

import android.content.Context
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.preferences.IPreferences
import com.kylecorry.luna.concurrency.BackgroundTask
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.units.Bearing
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.dem.DEM
import com.kylecorry.trail_sense.shared.events.IEventEmitter
import com.kylecorry.trail_sense.shared.events.IEventSubscriber
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.shared.preferences.SessionStateSubsystem
import com.kylecorry.trail_sense.shared.sensors.LocationSubsystem
import com.kylecorry.trail_sense.tools.beacons.domain.Beacon
import com.kylecorry.trail_sense.tools.beacons.domain.BeaconOwner
import com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence.BeaconService
import com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence.IBeaconService
import com.kylecorry.trail_sense.tools.navigation.NavigationToolRegistration
import com.kylecorry.trail_sense.tools.navigation.domain.Destination
import com.kylecorry.trail_sense.tools.navigation.domain.NavigationBearing
import com.kylecorry.trail_sense.tools.navigation.domain.NavigationBearingCalculator
import com.kylecorry.trail_sense.tools.navigation.domain.guidance.Guidance
import com.kylecorry.trail_sense.tools.navigation.domain.guidance.GuidanceInput
import com.kylecorry.trail_sense.tools.navigation.domain.paths.PathFollow
import com.kylecorry.trail_sense.tools.navigation.infrastructure.persistence.NavigationBearingService
import com.kylecorry.trail_sense.tools.paths.domain.Path
import com.kylecorry.trail_sense.tools.sensors.SensorsToolRegistration
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolEventEmitter
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolEventSubscriber
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.util.UUID

internal interface NavigatorSettings {
    val useTrueNorth: Boolean
    val lockBearingToLocation: Boolean
    val bearingDistance: Distance
    val useAutoDeclination: Boolean
    val declinationOverride: Float
    val arrivalDistance: Distance
    val offTrackDistance: Distance
}

class Navigator internal constructor(
    private val prefs: IPreferences,
    private val settings: NavigatorSettings,
    private val beacons: IBeaconService,
    private val bearings: NavigationBearingService,
    private val pathNavigator: PathNavigator,
    private val currentLocation: () -> Coordinate,
    private val currentElevation: () -> Distance,
    private val currentAccuracy: () -> Distance?,
    private val eventBus: IEventEmitter,
    eventSubscriber: IEventSubscriber,
    subscribeToLockBearingChanges: (onChanged: () -> Unit) -> Unit
) {

    private constructor(context: Context) : this(
        SessionStateSubsystem.getInstance(context).preferences,
        UserPreferencesNavigatorSettings(DependencyRegistry.get<UserPreferences>()),
        BeaconService(context),
        NavigationBearingService.getInstance(context),
        PathNavigator(context),
        DependencyRegistry.get<LocationSubsystem>().let { subsystem -> { subsystem.location } },
        DependencyRegistry.get<LocationSubsystem>().let { subsystem -> { subsystem.elevation } },
        DependencyRegistry.get<LocationSubsystem>().let { subsystem -> { subsystem.locationAccuracy } },
        ToolEventEmitter,
        ToolEventSubscriber,
        { onChanged ->
            val lockBearingKey = context.getString(R.string.pref_lock_bearing_to_location)
            PreferencesSubsystem.getInstance(context).preferences.onChange.subscribe { key ->
                if (key == lockBearingKey) {
                    onChanged()
                }
                true
            }
        }
    )

    private val beaconDestinationId = MutableStateFlow(prefs.getLong(BEACON_DESTINATION_ID_KEY))
    private val beaconDestinationInvalidationKey = MutableStateFlow(0)

    private val navigationBearing = bearings.getBearing()

    private val bearingInvalidationKey = MutableStateFlow(0)

    private val bearingDestination = combine(navigationBearing, bearingInvalidationKey) { bearing, _ ->
        bearing?.let {
            val startLocation = it.startLocation.takeIf { settings.lockBearingToLocation }
            Destination.Bearing(
                Bearing.from(it.bearing),
                settings.useTrueNorth,
                getDeclination(startLocation ?: currentLocation()),
                startLocation,
                settings.bearingDistance
            )
        }
    }

    private val beaconDestination = combine(beaconDestinationId, beaconDestinationInvalidationKey) { id, _ ->
        id?.let { beacons.getBeacon(it) }?.let { Destination.Beacon(it) }
    }

    val isRestoringNavigation = pathNavigator.isRestoring

    val destination =
        combine(bearingDestination, beaconDestination, pathNavigator.destination) { bearing, beacon, path ->
            path ?: beacon ?: bearing
        }

    suspend fun navigateAlongPath(path: Path, follow: PathFollow) {
        val replacing = prefs.getString(PENDING_STOP_KEY) != null || isNavigating()
        prefs.remove(PENDING_STOP_KEY)
        clearBeaconDestination()
        clearBearing()
        pathNavigator.navigate(path, follow, replacing)
    }

    private val listenTask = BackgroundTask {
        destination.collect {
            eventBus.broadcast(NavigationToolRegistration.BROADCAST_DESTINATION_CHANGED)
        }
    }

    init {
        if (prefs.getString(PENDING_STOP_KEY) != null) {
            finishCancellation()
        }
        listenTask.start()
        subscribeToLockBearingChanges {
            bearingInvalidationKey.update { it + 1 }
        }
        eventSubscriber.subscribe(SensorsToolRegistration.BROADCAST_LOCATION_CHANGED) { onLocationChanged() }
        prefs.onChange.subscribe { key ->
            if (key == BEACON_DESTINATION_ID_KEY) {
                val id = prefs.getLong(BEACON_DESTINATION_ID_KEY)
                if (beaconDestinationId.value != id) {
                    updateBeaconDestination(id)
                }
            }
            true
        }
    }

    private suspend fun onLocationChanged() {
        if (getDestination() == null) return
        pathNavigator.updateRoute()
        eventBus.broadcast(NavigationToolRegistration.BROADCAST_GUIDANCE_CHANGED)
    }

    suspend fun navigateTo(
        location: Coordinate,
        name: String = "",
        owner: BeaconOwner = BeaconOwner.User,
        elevation: Float? = null,
        useDemElevation: Boolean = elevation == null,
    ) {
        val id = onIO {
            val beacon = Beacon.temporary(
                location,
                elevation = if (useDemElevation) {
                    DEM.getElevation(location).takeIf { it.hasData }?.elevation
                } else {
                    elevation
                },
                name = name,
                visible = false,
                owner = owner
            )
            beacons.add(beacon)
        }
        navigateTo(id)
    }

    suspend fun navigateTo(beacon: Beacon) {
        navigateTo(beacon.id)
    }

    suspend fun navigateTo(beaconId: Long) {
        prefs.remove(PENDING_STOP_KEY)
        pathNavigator.cancel()
        setBeaconDestination(beaconId)
        clearBearing()
        eventBus.broadcast(NavigationToolRegistration.BROADCAST_NAVIGATION_STARTED)
    }

    private fun setBeaconDestination(beaconId: Long) {
        updateBeaconDestination(beaconId)
        prefs.putLong(BEACON_DESTINATION_ID_KEY, beaconId)
    }

    fun cancelBeaconNavigation() {
        val wasNavigating = getBeaconDestinationId() != null
        clearBeaconDestination()
        if (wasNavigating) {
            eventBus.broadcast(NavigationToolRegistration.BROADCAST_NAVIGATION_STOPPED)
        }
    }

    private fun clearBeaconDestination() {
        updateBeaconDestination(null)
        prefs.remove(BEACON_DESTINATION_ID_KEY)
    }

    private fun updateBeaconDestination(beaconId: Long?) {
        beaconDestinationId.value = beaconId
        beaconDestinationInvalidationKey.update { it + 1 }
    }

    fun cancelPathNavigation(pathId: Long) {
        if (pathNavigator.cancel(pathId)) {
            eventBus.broadcast(NavigationToolRegistration.BROADCAST_NAVIGATION_STOPPED)
        }
    }

    suspend fun cancelAllNavigation(offerUndo: suspend () -> Boolean = { false }) {
        val beaconId = getBeaconDestinationId()
        val bearing = navigationBearing.firstOrNull()
        val pathSession = pathNavigator.currentSession()
        if (beaconId == null && bearing == null && pathSession == null) return

        pathNavigator.cancel()
        clearBeaconDestination()
        clearBearing()

        val cancellation = UUID.randomUUID().toString()
        prefs.putString(PENDING_STOP_KEY, cancellation)
        val undo = offerUndo()
        if (prefs.getString(PENDING_STOP_KEY) != cancellation) return

        if (undo) {
            prefs.remove(PENDING_STOP_KEY)
            beaconId?.let { setBeaconDestination(it) }
            bearing?.let { bearings.setBearing(it) }
            pathSession?.let { pathNavigator.restore(it) }
        } else {
            finishCancellation()
        }
    }

    private fun finishCancellation() {
        prefs.remove(PENDING_STOP_KEY)
        eventBus.broadcast(NavigationToolRegistration.BROADCAST_NAVIGATION_STOPPED)
    }

    private suspend fun isNavigating(): Boolean {
        return getBeaconDestinationId() != null ||
                navigationBearing.firstOrNull() != null ||
                pathNavigator.currentSession() != null
    }

    fun getBeaconDestinationId(): Long? {
        return beaconDestinationId.value
    }

    suspend fun getDestination(): Destination? {
        pathNavigator.awaitRestore()
        return destination.firstOrNull()
    }

    suspend fun navigateToBearing(bearing: Float, startingLocation: Coordinate? = null) {
        prefs.remove(PENDING_STOP_KEY)
        pathNavigator.cancel()
        val navigationBearing = NavigationBearing(
            0,
            bearing,
            startingLocation,
            isActive = true,
            startTime = Instant.now()
        )
        clearBeaconDestination()
        bearings.setBearing(navigationBearing)
        eventBus.broadcast(NavigationToolRegistration.BROADCAST_NAVIGATION_STARTED)
    }

    suspend fun clearBearing() {
        bearings.setBearing(null)
    }

    fun getBearing(
        myLocation: Coordinate,
        destination: Destination,
        declination: Float
    ): Bearing {
        return getGuidance(
            destination,
            myLocation,
            currentElevation(),
            declination
        ).targetBearing
    }

    fun getCurrentGuidance(destination: Destination): Guidance {
        val location = currentLocation()
        return getGuidance(
            destination,
            location,
            currentElevation(),
            getDeclination(location),
            locationAccuracy = currentAccuracy()
        )
    }

    fun getGuidance(
        destination: Destination,
        location: Coordinate,
        elevation: Distance,
        declination: Float,
        useTrueNorthOverride: Boolean? = null,
        locationAccuracy: Distance? = null
    ): Guidance {
        val useTrueNorth = destination.usesTrueNorth(
            settings.useTrueNorth,
            useTrueNorthOverride
        )
        return destination.getGuidance(
            GuidanceInput(
                location,
                elevation,
                declination,
                useTrueNorth,
                settings.arrivalDistance,
                settings.offTrackDistance,
                locationAccuracy
            )
        )
    }

    private fun getDeclination(location: Coordinate): Float {
        return NavigationBearingCalculator.getDeclination(
            location,
            currentElevation().meters().value,
            System.currentTimeMillis(),
            settings.useAutoDeclination,
            settings.declinationOverride
        )
    }

    companion object {
        private const val PENDING_STOP_KEY = "pending_navigation_stop"
        internal const val BEACON_DESTINATION_ID_KEY = "last_beacon_id_long"

        private var instance: Navigator? = null

        @Synchronized
        fun getInstance(context: Context): Navigator {
            if (instance == null) {
                instance = Navigator(context.applicationContext)
            }
            return instance!!
        }
    }

}

private class UserPreferencesNavigatorSettings(private val userPrefs: UserPreferences) : NavigatorSettings {
    override val useTrueNorth get() = userPrefs.compass.useTrueNorth
    override val lockBearingToLocation get() = userPrefs.navigation.lockBearingToLocation
    override val bearingDistance get() = userPrefs.navigation.bearingDistance
    override val useAutoDeclination get() = userPrefs.useAutoDeclination
    override val declinationOverride get() = userPrefs.declinationOverride
    override val arrivalDistance get() = userPrefs.navigation.arrivalDistance
    override val offTrackDistance get() = userPrefs.navigation.offTrackDistance
}

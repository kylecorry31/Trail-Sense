package com.kylecorry.trail_sense.tools.navigation.infrastructure

import com.kylecorry.sol.units.Bearing
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.settings.migrations.InMemoryPreferences
import com.kylecorry.trail_sense.shared.events.EventData
import com.kylecorry.trail_sense.shared.events.FakeEventSubscriber
import com.kylecorry.trail_sense.shared.events.IEventEmitter
import com.kylecorry.trail_sense.tools.beacons.domain.Beacon
import com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence.IBeaconService
import com.kylecorry.trail_sense.tools.navigation.NavigationToolRegistration
import com.kylecorry.trail_sense.tools.navigation.domain.Destination
import com.kylecorry.trail_sense.tools.navigation.domain.guidance.Guidance
import com.kylecorry.trail_sense.tools.navigation.domain.paths.PathFollow
import com.kylecorry.trail_sense.tools.navigation.infrastructure.persistence.FakeNavigationBearingDao
import com.kylecorry.trail_sense.tools.navigation.infrastructure.persistence.NavigationBearingService
import com.kylecorry.trail_sense.tools.paths.domain.IPathService
import com.kylecorry.trail_sense.tools.paths.domain.Path
import com.kylecorry.trail_sense.tools.paths.domain.PathDirection
import com.kylecorry.trail_sense.tools.paths.domain.PathMetadata
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import com.kylecorry.trail_sense.tools.paths.domain.PathStyle
import com.kylecorry.trail_sense.tools.paths.infrastructure.persistence.IPathPreferences
import com.kylecorry.trail_sense.tools.sensors.SensorsToolRegistration
import java.util.Collections
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

internal class NavigatorTest {

    private class TestSettings : NavigatorSettings {
        override var useTrueNorth = true
        override var lockBearingToLocation = false
        override var bearingDistance = Distance.kilometers(5f).meters()
        override var useAutoDeclination = false
        override var declinationOverride = 0f
        override var arrivalDistance = Distance.meters(50f)
        override var offTrackDistance = Distance.meters(50f)
    }

    private val started = NavigationToolRegistration.BROADCAST_NAVIGATION_STARTED
    private val stopped = NavigationToolRegistration.BROADCAST_NAVIGATION_STOPPED

    private val beacon = Beacon(5, "Beacon", Coordinate(0.0, 0.01))
    private val otherBeacon = Beacon(6, "Other", Coordinate(0.01, 0.0))
    private val path = Path(1, "Path", PathStyle.default(), PathMetadata.empty)
    private val pathPoints = listOf(
        PathPoint(1, 1, Coordinate(0.0, 0.0)),
        PathPoint(2, 1, Coordinate(0.0, 0.01))
    )
    private val toEnd = PathFollow.Direction(PathDirection.ToEnd)
    private var location = Coordinate(0.0, 0.0)
    private var accuracy: Distance? = null

    private val events = FakeEventSubscriber()
    private lateinit var settings: TestSettings
    private lateinit var prefs: InMemoryPreferences
    private lateinit var bearings: NavigationBearingService
    private lateinit var navigator: Navigator
    private lateinit var broadcasts: MutableList<String>
    private var onBroadcast: (String) -> Unit = {}
    private var onLockBearingChanged: () -> Unit = {}

    @BeforeEach
    fun setup() {
        settings = TestSettings()
        prefs = InMemoryPreferences()
        bearings = NavigationBearingService(FakeNavigationBearingDao())
        broadcasts = Collections.synchronizedList(mutableListOf())

        navigator = createNavigator()
    }

    private fun createNavigator(): Navigator = runBlocking {
        val beacons = mock<IBeaconService>()
        whenever(beacons.getBeacon(5)).thenReturn(beacon)
        whenever(beacons.getBeacon(6)).thenReturn(otherBeacon)

        val paths = mock<IPathService>()
        whenever(paths.getPath(1)).thenReturn(path)
        whenever(paths.getWaypoints(1L)).thenReturn(pathPoints)
        val pathPrefs = mock<IPathPreferences> { on { elevationSmoothing } doReturn 0f }
        val emitter = object : IEventEmitter {
            override fun broadcast(eventId: String, data: EventData?) {
                broadcasts.add(eventId)
                onBroadcast(eventId)
            }
        }
        val pathNavigator = PathNavigator(
            pathPrefs,
            PathNavigationStore(InMemoryPreferences()),
            paths,
            { location },
            { null },
            emitter
        )

        Navigator(
            prefs,
            settings,
            beacons,
            bearings,
            pathNavigator,
            { location },
            { Distance.meters(0f) },
            { accuracy },
            emitter,
            events
        ) { onLockBearingChanged = it }
    }

    private fun destination() = runBlocking { navigator.getDestination() }

    // The destination listener broadcasts from a background thread
    private fun navigationEvents() =
        synchronized(broadcasts) { broadcasts.filter { it == started || it == stopped } }

    @Test
    fun `there is no destination initially`() {
        assertNull(destination())
    }

    @Test
    fun `navigating to a beacon sets the beacon as the destination`() {
        runBlocking { navigator.navigateTo(5) }

        assertEquals(5L, (destination() as Destination.Beacon).beacon.id)
        assertEquals(5L, navigator.getBeaconDestinationId())
        assertEquals(listOf(started), navigationEvents())
    }

    @Test
    fun `the beacon destination is saved and restored by a new navigator`() {
        runBlocking { navigator.navigateTo(5) }

        val restored = createNavigator()

        assertEquals(5L, restored.getBeaconDestinationId())
        assertEquals(5L, (runBlocking { restored.getDestination() } as Destination.Beacon).beacon.id)
    }

    @Test
    fun `a beacon destination changed externally is picked up`() {
        prefs.putLong(Navigator.BEACON_DESTINATION_ID_KEY, 6)
        prefs.onChange.publish(Navigator.BEACON_DESTINATION_ID_KEY)

        assertEquals(6L, (destination() as Destination.Beacon).beacon.id)
    }

    @Test
    fun `cancelling beacon navigation clears the destination`() {
        runBlocking { navigator.navigateTo(5) }

        navigator.cancelBeaconNavigation()

        assertNull(destination())
        assertNull(navigator.getBeaconDestinationId())
        assertNull(prefs.getLong(Navigator.BEACON_DESTINATION_ID_KEY))
        assertEquals(listOf(started, stopped), navigationEvents())
    }

    @Test
    fun `cancelling beacon navigation when there is none does not announce a stop`() {
        navigator.cancelBeaconNavigation()

        assertEquals(emptyList<String>(), navigationEvents())
    }

    @Test
    fun `navigating to a bearing sets the bearing as the destination`() {
        runBlocking { navigator.navigateToBearing(120f) }

        val bearing = destination() as Destination.Bearing
        assertEquals(120f, bearing.bearing.value)
        assertEquals(listOf(started), navigationEvents())
    }

    @Test
    fun `navigating to a bearing replaces a beacon destination`() {
        runBlocking { navigator.navigateTo(5) }

        runBlocking { navigator.navigateToBearing(120f) }

        assertTrue(destination() is Destination.Bearing)
        assertNull(navigator.getBeaconDestinationId())
    }

    @Test
    fun `navigating to a beacon replaces a bearing destination`() {
        runBlocking { navigator.navigateToBearing(120f) }

        runBlocking { navigator.navigateTo(5) }

        assertNull(runBlocking { bearings.getBearing().first() })
        assertTrue(destination() is Destination.Beacon)
    }

    @Test
    fun `clearing the bearing clears the destination`() {
        runBlocking {
            navigator.navigateToBearing(120f)
            navigator.clearBearing()
        }

        assertNull(destination())
    }

    @Test
    fun `a bearing only has a start location when locked to its location`() {
        val start = Coordinate(1.0, 2.0)
        runBlocking { navigator.navigateToBearing(120f, start) }
        assertNull((destination() as Destination.Bearing).startingLocation)

        settings.lockBearingToLocation = true
        onLockBearingChanged()

        assertEquals(start, (destination() as Destination.Bearing).startingLocation)
    }

    @Test
    fun `a bearing uses the configured north reference and distance`() {
        settings.useTrueNorth = false
        settings.declinationOverride = 7f
        settings.bearingDistance = Distance.meters(1234f)

        runBlocking { navigator.navigateToBearing(120f) }

        val bearing = destination() as Destination.Bearing
        assertEquals(false, bearing.isTrueNorth)
        assertEquals(7f, bearing.declination)
        assertEquals(Distance.meters(1234f), bearing.bearingDistance)
    }

    @Test
    fun `navigating along a path replaces the other destinations`() {
        runBlocking { navigator.navigateTo(5) }
        runBlocking { navigator.navigateToBearing(120f) }

        runBlocking { navigator.navigateAlongPath(path, toEnd) }

        val destination = destination() as Destination.Path
        assertEquals(path, destination.path)
        assertNull(navigator.getBeaconDestinationId())
        assertNull(runBlocking { bearings.getBearing().first() })
    }

    @Test
    fun `an invalid replacement ends the previous navigation`() = runBlocking {
        navigator.navigateToBearing(120f)
        navigator.navigateAlongPath(path, PathFollow.ToPoint(99))

        assertNull(navigator.getDestination())
        assertEquals(listOf(started, stopped), navigationEvents())
    }

    @Test
    fun `a valid replacement starts without an intervening stop`() = runBlocking {
        navigator.navigateTo(5)
        navigator.navigateAlongPath(path, toEnd)

        assertTrue(navigator.getDestination() is Destination.Path)
        assertEquals(listOf(started, started), navigationEvents())
    }

    @Test
    fun `cancelling a path announces a stop only for the navigated path`() {
        runBlocking { navigator.navigateAlongPath(path, toEnd) }
        destination()
        assertEquals(listOf(started), navigationEvents())
        broadcasts.clear()

        navigator.cancelPathNavigation(99)
        assertEquals(emptyList<String>(), navigationEvents())

        navigator.cancelPathNavigation(1)
        assertEquals(listOf(stopped), navigationEvents())
        assertNull(destination())
    }

    @Test
    fun `cancelling all navigation clears every destination`() {
        runBlocking { navigator.navigateTo(5) }

        runBlocking { navigator.cancelAllNavigation() }

        assertNull(destination())
    }

    @Test
    fun `cancelling navigation only announces a stop for an active destination`() = runBlocking {
        navigator.navigateTo(5)
        navigator.cancelAllNavigation {
            assertEquals(listOf(started), navigationEvents())
            false
        }
        navigator.cancelAllNavigation()
        assertEquals(listOf(started, stopped), navigationEvents())
    }

    @Test
    @Timeout(5)
    fun `an earlier cancellation cannot stop a later navigation pending undo`() = runBlocking {
        navigator.navigateTo(5)
        val first = CompletableDeferred<Boolean>()
        val cancelled = CompletableDeferred<Unit>()
        val job = launch {
            navigator.cancelAllNavigation {
                cancelled.complete(Unit)
                first.await()
            }
        }
        cancelled.await()
        navigator.navigateTo(6)
        navigator.cancelAllNavigation {
            first.complete(false)
            job.join()
            true
        }
        assertEquals(6L, navigator.getBeaconDestinationId())
        assertEquals(listOf(started, started), navigationEvents())
    }

    @Test
    fun `restart completes a pending cancellation once`() = runBlocking {
        navigator.navigateToBearing(90f)
        navigator.cancelAllNavigation {
            assertNull(createNavigator().getDestination())
            false
        }
        assertNull(createNavigator().getDestination())
        assertEquals(listOf(started, stopped), navigationEvents())
    }

    @Test
    fun `cancelled navigation to a beacon can be restored`() {
        runBlocking { navigator.navigateTo(5) }
        runBlocking { navigator.cancelAllNavigation { true } }

        assertEquals(5L, (destination() as Destination.Beacon).beacon.id)
        assertEquals(listOf(started), navigationEvents())
    }

    @Test
    fun `cancelled navigation to a bearing can be restored`() {
        runBlocking { navigator.navigateToBearing(120f, Coordinate(1.0, 2.0)) }
        runBlocking { navigator.cancelAllNavigation { true } }

        assertEquals(120f, (destination() as Destination.Bearing).bearing.value)
    }

    @Test
    fun `cancelled navigation along a path can be restored`() {
        runBlocking { navigator.navigateAlongPath(path, toEnd) }
        runBlocking { navigator.cancelAllNavigation { true } }

        assertEquals(path, (destination() as Destination.Path).path)
    }

    @Test
    fun `cancelled navigation is not restored or stopped over new navigation`() {
        runBlocking { navigator.navigateTo(5) }
        runBlocking {
            navigator.cancelAllNavigation {
                navigator.navigateTo(6)
                broadcasts.clear()
                true
            }
        }

        assertEquals(6L, (destination() as Destination.Beacon).beacon.id)
        assertEquals(emptyList<String>(), navigationEvents())
    }

    @Test
    fun `guidance uses the true north setting unless overridden`() {
        val destination = Destination.Beacon(beacon)
        val elevation = Distance.meters(0f)

        val trueNorth = navigator.getGuidance(destination, location, elevation, 10f)
        val magnetic = navigator.getGuidance(destination, location, elevation, 10f, false)
        settings.useTrueNorth = false
        val configuredMagnetic = navigator.getGuidance(destination, location, elevation, 10f)

        assertEquals(90f, trueNorth.targetBearing.value, 0.1f)
        assertEquals(80f, magnetic.targetBearing.value, 0.1f)
        assertEquals(80f, configuredMagnetic.targetBearing.value, 0.1f)
    }

    private fun guidanceChanges() =
        synchronized(broadcasts) { broadcasts.count { it == NavigationToolRegistration.BROADCAST_GUIDANCE_CHANGED } }

    @Test
    fun `announces new guidance when the location changes while navigating`() = runBlocking {
        events.publish(SensorsToolRegistration.BROADCAST_LOCATION_CHANGED)
        assertEquals(0, guidanceChanges())

        navigator.navigateTo(5)
        events.publish(SensorsToolRegistration.BROADCAST_LOCATION_CHANGED)
        assertEquals(1, guidanceChanges())
    }

    @Test
    fun `the route is updated before new path guidance is announced`() = runBlocking {
        navigator.navigateAlongPath(path, toEnd)
        val route = (navigator.getDestination() as Destination.Path).route
        var remainingWhenAnnounced = Float.NaN
        onBroadcast = {
            if (it == NavigationToolRegistration.BROADCAST_GUIDANCE_CHANGED) {
                remainingWhenAnnounced = route.guidance.remainingDistance.meters().value
            }
        }

        location = pathPoints.last().coordinate
        events.publish(SensorsToolRegistration.BROADCAST_LOCATION_CHANGED)

        assertEquals(0f, remainingWhenAnnounced, 1f)
    }

    @Test
    fun `current guidance uses the latest location and accuracy`() = runBlocking {
        navigator.navigateAlongPath(path, toEnd)
        val destination = navigator.getDestination()!!

        location = Coordinate(55 / METERS_PER_DEGREE, 0.0)
        events.publish(SensorsToolRegistration.BROADCAST_LOCATION_CHANGED)
        val withoutAccuracy = navigator.getCurrentGuidance(destination)
        accuracy = Distance.meters(10f)
        val withAccuracy = navigator.getCurrentGuidance(destination)

        assertEquals(55f, withoutAccuracy.offRouteDistance!!.meters().value, 1f)
        assertTrue(withoutAccuracy.offTrack)
        assertFalse(withAccuracy.offTrack)
    }

    private fun guidance(destination: Destination, location: Coordinate, accuracy: Float? = null): Guidance {
        val locationAccuracy = accuracy?.let { Distance.meters(it) }
        (destination as? Destination.Path)?.route?.navigate(location, locationAccuracy)
        return navigator.getGuidance(
            destination,
            location,
            Distance.meters(0f),
            0f,
            locationAccuracy = locationAccuracy
        )
    }

    @ParameterizedTest
    @CsvSource(
        "5, 4, true",
        "5, 7, false",
        "50, 49, true",
        "50, 52, false"
    )
    fun `arrives at beacons and the end of paths within the arrival distance`(
        arrivalDistance: Float,
        distanceToEnd: Double,
        arrived: Boolean
    ) {
        settings.arrivalDistance = Distance.meters(arrivalDistance)
        val nearEnd = Coordinate(0.0, 0.01 - distanceToEnd / METERS_PER_DEGREE)
        val pathDestination = Destination.Path(path, pathPoints)
        pathDestination.route.restorePosition(Distance.meters(location.distanceTo(nearEnd)), nearEnd)

        assertEquals(arrived, guidance(Destination.Beacon(beacon), nearEnd).arrived)
        assertEquals(arrived, guidance(pathDestination, nearEnd).arrived)
    }

    @ParameterizedTest
    @CsvSource(
        "24, , true, false",
        "27, , false, false",
        "49, , false, false",
        "52, , false, true",
        "24, 10, true, false",
        "55, 10, false, false",
        "62, 10, false, true"
    )
    fun `is off track beyond the distance and accuracy and on track within half the distance`(
        distanceFromRoute: Double,
        accuracy: Float?,
        onTrack: Boolean,
        offTrack: Boolean
    ) {
        val offRoute = Coordinate(distanceFromRoute / METERS_PER_DEGREE, 0.005)
        val bearing = Destination.Bearing(Bearing.from(90f), true, 0f, location)

        for (destination in listOf(bearing, Destination.Path(path, pathPoints))) {
            val guidance = guidance(destination, offRoute, accuracy)
            assertEquals(onTrack, guidance.onTrack)
            assertEquals(offTrack, guidance.offTrack)
        }
    }

    @Test
    fun `is neither on nor off track without a route`() {
        val guidance = guidance(Destination.Beacon(beacon), location)

        assertFalse(guidance.onTrack)
        assertFalse(guidance.offTrack)
    }

    @Test
    fun `bearing is the target bearing of the guidance`() {
        val bearing = navigator.getBearing(location, Destination.Beacon(beacon), 0f)

        assertEquals(90f, bearing.value, 0.1f)
    }

    private companion object {
        const val METERS_PER_DEGREE = 111_195.0
    }
}

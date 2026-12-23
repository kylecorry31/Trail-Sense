package com.kylecorry.trail_sense.tools.navigation.infrastructure.alerts

import com.kylecorry.sol.units.Bearing
import com.kylecorry.trail_sense.settings.migrations.InMemoryPreferences
import com.kylecorry.trail_sense.shared.events.FakeEventSubscriber
import com.kylecorry.trail_sense.tools.navigation.NavigationToolRegistration
import com.kylecorry.trail_sense.tools.navigation.domain.Destination
import com.kylecorry.trail_sense.tools.navigation.domain.guidance.Guidance
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.kotlin.any
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify

internal class NavigationAlertMonitorTest {

    private val sessionState = InMemoryPreferences()
    private val alerter = mock<NavigationAlerter>()
    private var events = FakeEventSubscriber()
    private val first = Destination.Bearing(Bearing.from(0f), true, 0f)
    private val second = Destination.Bearing(Bearing.from(90f), true, 0f)
    private var destination: Destination? = first
    private var guidance = Guidance(Bearing.from(0f))

    @BeforeEach
    fun setup() {
        startApp()
    }

    private fun startApp() {
        events = FakeEventSubscriber()
        NavigationAlertMonitor(
            sessionState,
            alerter,
            { destination },
            { guidance },
            events
        )
    }

    private fun move(arrived: Boolean = false, offTrack: Boolean = false) {
        guidance = Guidance(Bearing.from(0f), arrived = arrived, onTrack = !offTrack, offTrack = offTrack)
        events.publish(NavigationToolRegistration.BROADCAST_GUIDANCE_CHANGED)
    }

    @Test
    fun `alerts once when arriving`() {
        move()
        verify(alerter, never()).alertArrived(any())

        move(arrived = true)
        move(arrived = true)
        move()
        move(arrived = true)

        verify(alerter, times(1)).alertArrived(first)
    }

    @Test
    fun `alerts each time the track is left and dismisses the alert on return`() {
        move()
        move(offTrack = true)
        move(offTrack = true)
        verify(alerter, times(1)).alertOffTrack(eq(first), any())
        verify(alerter, never()).dismissOffTrack()

        move()
        verify(alerter, times(1)).dismissOffTrack()

        move(offTrack = true)
        verify(alerter, times(2)).alertOffTrack(eq(first), any())
    }

    @Test
    fun `does not repeat alerts after the app restarts`() {
        move()
        move(offTrack = true)
        startApp()
        move(offTrack = true)
        verify(alerter, times(1)).alertOffTrack(any(), any())

        move(arrived = true)
        startApp()
        move(arrived = true)
        verify(alerter, times(1)).alertArrived(any())
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            NavigationToolRegistration.BROADCAST_NAVIGATION_STARTED,
            NavigationToolRegistration.BROADCAST_NAVIGATION_STOPPED
        ]
    )
    fun `starting or stopping navigation dismisses the alerts and allows new ones`(event: String) {
        move(arrived = true)
        clearInvocations(alerter)

        destination = second
        events.publish(event)
        verify(alerter).dismissArrived()
        verify(alerter).dismissOffTrack()

        move(arrived = true)
        verify(alerter, times(1)).alertArrived(second)
    }

    @Test
    fun `does not alert when not navigating`() {
        destination = null

        move(arrived = true)

        verify(alerter, never()).alertArrived(any())
    }
}

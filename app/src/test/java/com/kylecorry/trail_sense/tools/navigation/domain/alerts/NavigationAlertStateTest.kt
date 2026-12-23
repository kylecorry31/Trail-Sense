package com.kylecorry.trail_sense.tools.navigation.domain.alerts

import com.kylecorry.sol.units.Bearing
import com.kylecorry.trail_sense.tools.navigation.domain.guidance.Guidance
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

internal class NavigationAlertStateTest {

    @ParameterizedTest
    @CsvSource(
        "NotJoined, true, false, OnTrack",
        "NotJoined, false, false, NotJoined",
        "NotJoined, false, true, NotJoined",
        "OnTrack, true, false, OnTrack",
        "OnTrack, false, false, OnTrack",
        "OnTrack, false, true, OffTrack",
        "OffTrack, true, false, OnTrack",
        "OffTrack, false, false, OffTrack",
        "OffTrack, false, true, OffTrack"
    )
    fun `goes off track only after joining the route and stays off track until back on it`(
        current: TrackStatus,
        onTrack: Boolean,
        offTrack: Boolean,
        expected: TrackStatus
    ) {
        val state = NavigationAlertState(trackStatus = current)
            .update(Guidance(Bearing.from(0f), onTrack = onTrack, offTrack = offTrack))

        assertEquals(NavigationAlertState(false, expected), state)
    }

    @Test
    fun `leaving the destination after arriving changes nothing`() {
        val arrived = NavigationAlertState(trackStatus = TrackStatus.OffTrack)
            .update(Guidance(Bearing.from(0f), arrived = true))

        assertEquals(NavigationAlertState(true, TrackStatus.OnTrack), arrived)
        assertEquals(arrived, arrived.update(Guidance(Bearing.from(0f), offTrack = true)))
    }
}

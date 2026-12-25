package com.kylecorry.trail_sense.tools.waterpurification.ui

import com.kylecorry.trail_sense.shared.extensions.Loaded
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant

class WaterPurificationScreenTest {

    private val now = Instant.ofEpochSecond(1000)
    private val boilTime = Loaded.Ready(Duration.ofMinutes(3))

    @Test
    fun showsLoadingUntilTheBoilTimeIsKnown() {
        assertEquals(WaterPurificationScreen.Loading, WaterPurificationScreen.from(now, null, Loaded.Loading))
    }

    @Test
    fun showsLoadingWhileTheBoilTimeIsOutdated() {
        val outdated = boilTime.copy(isOutdated = true)

        assertEquals(WaterPurificationScreen.Loading, WaterPurificationScreen.from(now, null, outdated))
    }

    @Test
    fun isReadyWhenTheTimerIsNotRunning() {
        val expected = WaterPurificationScreen.Ready(Duration.ofMinutes(3))

        assertEquals(expected, WaterPurificationScreen.from(now, null, boilTime))
        assertEquals(expected, WaterPurificationScreen.from(now, now, boilTime))
        assertEquals(expected, WaterPurificationScreen.from(now, now.minusSeconds(1), boilTime))
    }

    @Test
    fun showsTheTimeLeftEvenIfTheBoilTimeIsLoading() {
        val end = now.plusMillis(59_500)

        assertEquals(WaterPurificationScreen.Running(59), WaterPurificationScreen.from(now, end, boilTime))
        assertEquals(WaterPurificationScreen.Running(59), WaterPurificationScreen.from(now, end, Loaded.Loading))
    }
}

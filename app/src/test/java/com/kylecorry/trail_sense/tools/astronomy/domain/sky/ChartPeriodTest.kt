package com.kylecorry.trail_sense.tools.astronomy.domain.sky

import com.kylecorry.sol.math.Range
import com.kylecorry.sol.time.Time.duration
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.TimeZone

internal class ChartPeriodTest {

    private val zone = ZoneId.of("America/New_York")
    private val originalZone = TimeZone.getDefault()
    private val now = time(6, 21, 15)

    @BeforeEach
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
    }

    @AfterEach
    fun tearDown() {
        TimeZone.setDefault(originalZone)
    }

    @Test
    fun coversTheDayOfTheTime() {
        val period = ChartPeriod.get(time(6, 22, 9), now, centered = false)

        assertEquals(Range(time(6, 22, 0), time(6, 23, 0)), period)
    }

    @Test
    fun isCenteredOnNow() {
        val period = ChartPeriod.get(time(6, 21, 20), now, centered = true)

        assertEquals(Range(time(6, 21, 3), time(6, 22, 3)), period)
    }

    @Test
    fun coversTheDayWhenTheTimeIsOutsideOfTheCenteredPeriod() {
        val period = ChartPeriod.get(time(6, 25, 9), now, centered = true)

        assertEquals(Range(time(6, 25, 0), time(6, 26, 0)), period)
    }

    @Test
    fun coversTheWholeDayWhenTheClocksChange() {
        val spring = ChartPeriod.get(time(3, 9, 12), now, centered = false)
        val fall = ChartPeriod.get(time(11, 2, 12), now, centered = false)

        assertEquals(Duration.ofHours(23), spring.duration())
        assertEquals(Duration.ofHours(25), fall.duration())
    }

    private fun time(month: Int, day: Int, hour: Int): Instant {
        return ZonedDateTime.of(2025, month, day, hour, 0, 0, 0, zone).toInstant()
    }
}

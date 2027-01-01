package com.kylecorry.trail_sense.tools.astronomy.domain

import com.kylecorry.sol.science.astronomy.SunTimesMode
import com.kylecorry.sol.units.Coordinate
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.TimeZone

internal class SunAlertPlannerTest {

    private val utc = ZoneId.of("UTC")
    private val planner = SunAlertPlanner(Duration.ofHours(1))
    private lateinit var originalTimeZone: TimeZone

    private val eveningSunsets = sunEvents(
        "2027-03-10T18:00:00",
        "2027-03-11T18:01:00",
        "2027-03-12T18:02:00"
    )

    private val sunsetsAfterMidnight = sunEvents(
        "2027-06-20T00:11:46",
        "2027-06-21T00:12:14",
        "2027-06-22T00:12:30"
    )

    @BeforeEach
    fun setup() {
        originalTimeZone = TimeZone.getDefault()
    }

    @AfterEach
    fun tearDown() {
        TimeZone.setDefault(originalTimeZone)
    }

    @Test
    fun `alerts before a sunset that is after midnight`() {
        val plan = plan(time("2027-06-20T23:12:14"), sunsetsAfterMidnight)

        assertEquals(time("2027-06-21T00:12:14"), plan.eventToAlert)
        assertEquals(time("2027-06-21T23:12:30"), plan.nextRun)
    }

    @Test
    fun `waits for the alert time of a sunset that is after midnight`() {
        val plan = plan(time("2027-06-20T12:00:00"), sunsetsAfterMidnight)

        assertNull(plan.eventToAlert)
        assertEquals(time("2027-06-20T23:12:14"), plan.nextRun)
    }

    @Test
    fun `waits for the alert time of todays sunset`() {
        val plan = plan(time("2027-03-10T09:00:00"), eveningSunsets)

        assertNull(plan.eventToAlert)
        assertEquals(time("2027-03-10T17:00:00"), plan.nextRun)
    }

    @ParameterizedTest
    @CsvSource(
        "2027-03-10T16:40:00",
        "2027-03-10T17:00:00",
        "2027-03-10T17:59:59",
        "2027-03-10T18:00:00"
    )
    fun `alerts from shortly before the alert time until the sunset`(now: String) {
        val plan = plan(time(now), eveningSunsets)

        assertEquals(time("2027-03-10T18:00:00"), plan.eventToAlert)
        assertEquals(time("2027-03-11T17:01:00"), plan.nextRun)
    }

    @Test
    fun `skips a sunset that just passed`() {
        val plan = plan(time("2027-03-10T18:00:01"), eveningSunsets)

        assertNull(plan.eventToAlert)
        assertEquals(time("2027-03-11T17:01:00"), plan.nextRun)
    }

    @ParameterizedTest
    @CsvSource(
        "2027-03-10T06:05:00, true",
        "2027-03-10T06:05:01, false"
    )
    fun `alerts until the end of the window after the event`(now: String, shouldAlert: Boolean) {
        val sunrises = sunEvents("2027-03-10T06:00:00", "2027-03-11T05:59:00")
        val planner = SunAlertPlanner(Duration.ZERO, Duration.ofMinutes(5))

        val plan = planner.plan(time(now), LocalDate.MIN) { sunrises[it] }

        assertEquals(
            if (shouldAlert) time("2027-03-10T06:00:00") else null,
            plan.eventToAlert
        )
        assertEquals(time("2027-03-11T05:59:00"), plan.nextRun)
    }

    @Test
    fun `alerts for a sunrise just before midnight after the date changes`() {
        val sunrises = sunEvents("2027-03-10T23:58:00", "2027-03-11T23:57:00")
        val planner = SunAlertPlanner(Duration.ZERO, Duration.ofMinutes(5))

        val plan = planner.plan(time("2027-03-11T00:02:00"), LocalDate.MIN) { sunrises[it] }

        assertEquals(time("2027-03-10T23:58:00"), plan.eventToAlert)
        assertEquals(time("2027-03-11T23:57:00"), plan.nextRun)
    }

    @Test
    fun `does not alert twice for a sunset`() {
        val plan = plan(
            time("2027-06-20T23:30:00"),
            sunsetsAfterMidnight,
            lastAlertDate = LocalDate.of(2027, 6, 21)
        )

        assertNull(plan.eventToAlert)
        assertEquals(time("2027-06-21T23:12:30"), plan.nextRun)
    }

    @Test
    fun `alerts when the last alert was for the sunset earlier the same day`() {
        val plan = plan(
            time("2027-06-20T23:12:14"),
            sunsetsAfterMidnight,
            lastAlertDate = LocalDate.of(2027, 6, 20)
        )

        assertEquals(time("2027-06-21T00:12:14"), plan.eventToAlert)
    }

    @Test
    fun `does not alert again when the alert time is increased`() {
        val planner = SunAlertPlanner(Duration.ofHours(3))

        val plan = planner.plan(
            time("2027-03-10T17:05:00"),
            LocalDate.of(2027, 3, 10)
        ) { eveningSunsets[it] }

        assertNull(plan.eventToAlert)
        assertEquals(time("2027-03-11T15:01:00"), plan.nextRun)
    }

    @Test
    fun `finds the next sunset when a date has none`() {
        val sunsets = sunEvents("2027-06-15T23:59:52", "2027-06-17T00:01:00")

        val plan = plan(time("2027-06-15T23:59:55"), sunsets)

        assertNull(plan.eventToAlert)
        assertEquals(time("2027-06-16T23:01:00"), plan.nextRun)
    }

    @Test
    fun `checks again tomorrow when the sun does not set`() {
        val plan = plan(time("2027-06-20T12:00:00"), emptyMap())

        assertNull(plan.eventToAlert)
        assertEquals(time("2027-06-21T12:00:00"), plan.nextRun)
    }

    @Test
    fun `keeps the alert time across a daylight saving change`() {
        val london = ZoneId.of("Europe/London")
        val sunsets = sunEvents("2027-03-27T18:30:00", "2027-03-28T19:32:00", zone = london)

        val plan = plan(time("2027-03-27T20:00:00", london), sunsets)

        assertEquals(time("2027-03-28T18:32:00", london), plan.nextRun)
    }

    @ParameterizedTest
    @CsvSource(
        "64.1466, -21.9426, Atlantic/Reykjavik",
        "64.8378, -147.7164, America/Anchorage",
        "69.6492, 18.9553, Europe/Oslo",
        "42.36, -71.06, America/New_York"
    )
    fun `alerts once for every sunset of the year`(latitude: Double, longitude: Double, zoneId: String) {
        val zone = ZoneId.of(zoneId)
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        val location = Coordinate(latitude, longitude)
        val service = AstronomyService()
        val getSunset = { date: LocalDate ->
            service.getSunTimes(location, SunTimesMode.Actual, date).set
        }

        val start = LocalDate.of(2027, 1, 1)
        val end = LocalDate.of(2028, 1, 1)
        var now = start.atStartOfDay(zone)
        var lastAlertDate = LocalDate.MIN
        val alerts = mutableListOf<ZonedDateTime>()
        while (now.toLocalDate() < end) {
            val plan = planner.plan(now, lastAlertDate, getSunset)
            plan.eventToAlert?.let {
                assertEquals(it.minusHours(1).toInstant(), now.toInstant())
                lastAlertDate = it.toLocalDate()
                alerts.add(it)
            }
            assertTrue(plan.nextRun.isAfter(now.plusMinutes(1))) {
                "Scheduled ${plan.nextRun} at $now"
            }
            now = plan.nextRun
        }

        val expected = generateSequence(start.plusDays(1)) { it.plusDays(1) }
            .takeWhile { it < end }
            .mapNotNull { getSunset(it)?.toInstant() }
            .toList()
        val actual = alerts.map { it.toInstant() }
        assertEquals(emptyList<Any>(), expected - actual.toSet())
        assertEquals(actual.distinct(), actual)
    }

    private fun plan(
        now: ZonedDateTime,
        events: Map<LocalDate, ZonedDateTime>,
        lastAlertDate: LocalDate = LocalDate.MIN
    ): SunAlertPlan {
        return planner.plan(now, lastAlertDate) { events[it] }
    }

    private fun sunEvents(vararg times: String, zone: ZoneId = utc): Map<LocalDate, ZonedDateTime> {
        return times.map { time(it, zone) }.associateBy { it.toLocalDate() }
    }

    private fun time(value: String, zone: ZoneId = utc): ZonedDateTime {
        return LocalDateTime.parse(value).atZone(zone)
    }
}

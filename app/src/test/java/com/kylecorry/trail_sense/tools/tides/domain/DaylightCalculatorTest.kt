package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.sol.units.Coordinate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

class DaylightCalculatorTest {

    private val calculator = DaylightCalculator()

    @Test
    fun alternatesDaysAndNights() {
        val start = LocalDate.of(2026, 3, 19)
        val end = LocalDate.of(2026, 3, 22)

        val periods = calculator.getPeriods(Coordinate(42.36, -71.06), start, end)

        assertEquals(start.atStartOfDay(ZoneId.systemDefault()).toInstant(), periods.first().start)
        assertEquals(end.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant(), periods.last().end)
        periods.zipWithNext().forEach { (first, second) ->
            assertEquals(first.end, second.start)
            assertTrue(first.isDay != second.isDay)
        }
        periods.drop(1).dropLast(1).forEach {
            assertEquals(12f, Duration.between(it.start, it.end).toMinutes() / 60f, 0.5f)
        }
    }

    @Test
    fun isOnePeriodDuringPolarDayAndNight() {
        val tromso = Coordinate(69.65, 18.96)

        val summer = calculator.getPeriods(tromso, LocalDate.of(2026, 6, 20), LocalDate.of(2026, 6, 24))
        val winter = calculator.getPeriods(tromso, LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 24))

        assertEquals(listOf(true), summer.map { it.isDay })
        assertEquals(listOf(false), winter.map { it.isDay })
    }
}

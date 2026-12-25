package com.kylecorry.trail_sense.tools.tides.ui

import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.trail_sense.tools.tides.domain.TideListEntry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneOffset

class TideTableScreenTest {

    private val today = LocalDate.of(2024, 6, 21)

    @Test
    fun marksPastTidesAndTheNextTide() {
        val screen = from(listOf(day(today, 2, 8, 14), day(today.plusDays(1), 3)))

        val rows = screen.days.flatMap { it.rows }
        assertEquals(listOf(true, true, false, false), rows.map { it.isPast })
        assertEquals(listOf(false, false, true, false), rows.map { it.isNext })
    }

    @Test
    fun theNextTideCanBeTomorrow() {
        val screen = from(listOf(day(today, 2, 8), day(today.plusDays(1), 3, 9)))

        assertEquals(listOf(false, false), screen.days[0].rows.map { it.isNext })
        assertEquals(listOf(true, false), screen.days[1].rows.map { it.isNext })
    }

    @Test
    fun hasNoNextTideWhenTheTableStartsAfterToday() {
        val screen = from(listOf(day(today.plusDays(1), 3, 9)))

        assertFalse(screen.days.single().rows.any { it.isNext || it.isPast })
    }

    @Test
    fun hasHeightsWhenAnyTideHasOne() {
        assertFalse(from(emptyList()).hasHeights)
        assertFalse(from(listOf(day(today, 2))).hasHeights)
        val withHeight = TideListEntry(Tide.high(time(today, 14), 1f), false)
        assertTrue(from(listOf(day(today, 2), today to listOf(withHeight))).hasHeights)
    }

    private fun from(days: List<Pair<LocalDate, List<TideListEntry>>>) =
        TideTableScreen.from(days, time(today, 12).toInstant(), today)

    private fun day(date: LocalDate, vararg hours: Int) =
        date to hours.map { TideListEntry(Tide.high(time(date, it)), true) }

    private fun time(date: LocalDate, hour: Int) = date.atTime(hour, 0).atZone(ZoneOffset.UTC)
}

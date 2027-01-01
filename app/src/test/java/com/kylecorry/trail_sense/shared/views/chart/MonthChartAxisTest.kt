package com.kylecorry.trail_sense.shared.views.chart

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import java.time.LocalDate
import java.time.Year

class MonthChartAxisTest {

    @ParameterizedTest
    @ValueSource(ints = [2023, 2024])
    fun `positions convert back to the same date`(year: Int) {
        val dates = (1..Year.of(year).length()).map { LocalDate.ofYearDay(year, it) }

        val converted = dates.map { MonthChartAxis.getDate(MonthChartAxis.getPosition(it), year) }

        assertEquals(dates, converted)
    }

    @ParameterizedTest
    @CsvSource(
        "-3, 2024-01-01",
        "0.5, 2024-01-01",
        "1.5, 2024-02-01",
        "2, 2024-02-15",
        "12.5, 2024-12-31",
        "20, 2024-12-31"
    )
    fun `converts a chart position to a calendar date`(position: Float, expected: LocalDate) {
        assertEquals(expected, MonthChartAxis.getDate(position, 2024))
    }

    @Test
    fun `the middle of a month is at the month number`() {
        assertEquals(6f, MonthChartAxis.getPosition(LocalDate.of(2024, 6, 15)), 0.05f)
    }
}

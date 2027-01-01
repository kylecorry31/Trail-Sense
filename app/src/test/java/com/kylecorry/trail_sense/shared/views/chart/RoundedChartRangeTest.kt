package com.kylecorry.trail_sense.shared.views.chart

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class RoundedChartRangeTest {

    @ParameterizedTest
    @CsvSource(
        "1010, 1016, 1, 40, 10, 990, 1030",
        "29.83, 29.96, 0.03, 1.18, 0.1, 29.3, 30.5",
        "37, 55, 5, 10, 5, 30, 60",
        "-12, -4, 5, 10, 5, -25, 5",
        "960, 1020, 1, 40, 10, 950, 1030",
        "1000, 1040, 1, 40, 10, 990, 1050"
    )
    fun `the range is rounded and has every value`(
        lowest: Float,
        highest: Float,
        margin: Float,
        minimumRange: Float,
        rounding: Float,
        expectedStart: Float,
        expectedEnd: Float
    ) {
        val range = RoundedChartRange.of(listOf(highest, lowest), margin, minimumRange, rounding)

        assertEquals(expectedStart, range.start, 0.001f)
        assertEquals(expectedEnd, range.end, 0.001f)
    }

    @ParameterizedTest
    @CsvSource(
        "18, 82, 5, 60, 10, 90",
        "70, 80, 5, 60, 50, 110",
        "-8, 28, 5, 35, -15, 35",
        "490, 510, 33, 328, 300, 700",
        "1234, 5678, 33, 328, 1000, 6000",
        "29.83, 29.96, 0.03, 1.18, 29.2, 30.4",
        "5, 5, 0, 10, 0, 10"
    )
    fun `the rounding suits the range`(
        lowest: Float,
        highest: Float,
        margin: Float,
        minimumRange: Float,
        expectedStart: Float,
        expectedEnd: Float
    ) {
        val range = RoundedChartRange.of(listOf(highest, lowest), margin, minimumRange)

        assertEquals(expectedStart, range.start, 0.001f)
        assertEquals(expectedEnd, range.end, 0.001f)
    }

    @ParameterizedTest
    @CsvSource(
        "1, 1",
        "2.8, 3",
        "4.6, 6",
        "10, 10",
        "11, 12",
        "20, 20",
        "100, 100",
        "117, 120",
        "250, 300",
        "2750, 3000",
        "17000, 20000"
    )
    fun `the range from zero includes the maximum`(maximum: Float, expectedEnd: Float) {
        val range = RoundedChartRange.fromZero(maximum)

        assertEquals(0f, range.start)
        assertEquals(expectedEnd, range.end, 0.001f)
    }

    @ParameterizedTest
    @CsvSource("0.3, 0.5", "1, 1", "1.2, 2", "4, 5", "7, 10", "30, 50")
    fun `the label spacing is rounded up`(minimum: Float, expected: Float) {
        assertEquals(expected, RoundedChartRange.getLabelSpacing(minimum), 0.001f)
    }
}

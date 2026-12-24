package com.kylecorry.trail_sense.tools.weather.ui.charts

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
    fun theRangeIsRoundedAndHasEveryValue(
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
}

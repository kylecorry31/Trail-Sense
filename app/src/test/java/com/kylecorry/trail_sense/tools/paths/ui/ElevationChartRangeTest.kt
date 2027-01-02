package com.kylecorry.trail_sense.tools.paths.ui

import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.DistanceUnits
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class ElevationChartRangeTest {

    @ParameterizedTest
    @CsvSource(
        "Meters, 100, 200",
        "Feet, 300, 700"
    )
    fun `the range is round in the units`(units: DistanceUnits, expectedStart: Float, expectedEnd: Float) {
        val range = ElevationChartRange.of(listOf(103f, 197f), margin = 0f, minimumRange = 10f, units)

        assertEquals(expectedStart, Distance.meters(range.start).convertTo(units).value, 0.01f)
        assertEquals(expectedEnd, Distance.meters(range.end).convertTo(units).value, 0.01f)
    }
}

package com.kylecorry.trail_sense.tools.tides.domain.waterlevel

import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.science.oceanography.waterlevel.IWaterLevelCalculator
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

internal class TideWaterLevelCalculatorFactoryTest {

    @Test
    fun `calculates water levels from a tide source`() {
        val source = TideSource(
            0, listOf(
                Tide.high(time(10, 1, 42), 3.25f),
                Tide.high(time(10, 14, 0), 2.71f),
                Tide.low(time(10, 19, 27), 0.39f),
                Tide.high(time(11, 14, 56), 2.54f),
                Tide.low(time(11, 20, 20), 0.4f),
            )
        )

        val calculator = TideWaterLevelCalculatorFactory().create(source)

        check(calculator, time(9, 13, 7), 3.25f)
        check(calculator, time(9, 18, 33), 0.39f)
        check(calculator, time(10, 1, 42), 3.25f, true)
        check(calculator, time(10, 8, 23), 0.4f)
        check(calculator, time(10, 14, 0), 2.71f, true)
        check(calculator, time(10, 19, 27), 0.39f, true)
        check(calculator, time(11, 2, 37), 2.54f)
        check(calculator, time(11, 9, 25), 0.39f)
        check(calculator, time(11, 14, 56), 2.54f, true)
        check(calculator, time(11, 20, 20), 0.4f, true)
        check(calculator, time(12, 3, 37), 3.07f)
        check(calculator, time(12, 10, 11), 0.56f)
    }

    @Test
    fun `calculates water levels outside the supported years`() {
        val source = TideSource(
            0, listOf(
                Tide.high(ZonedDateTime.of(1990, 1, 1, 0, 0, 0, 0, ZoneId.of("UTC")), 3f),
                Tide.low(ZonedDateTime.of(1990, 1, 1, 6, 0, 0, 0, ZoneId.of("UTC")), 1f),
            )
        )

        val calculator = TideWaterLevelCalculatorFactory().create(source)

        assertEquals(
            0f,
            calculator.calculate(ZonedDateTime.of(1990, 1, 1, 3, 0, 0, 0, ZoneId.of("UTC"))),
            0.0001f
        )
        assertEquals(
            0f,
            calculator.calculate(ZonedDateTime.of(3001, 1, 1, 0, 0, 0, 0, ZoneId.of("UTC"))),
            0.0001f
        )
    }

    private fun check(
        calculator: IWaterLevelCalculator,
        time: ZonedDateTime,
        height: Float,
        exact: Boolean = false
    ) {
        assertEquals(height, calculator.calculate(time), if (exact) 0.0001f else 0.2f)
    }

    private fun time(day: Int, hour: Int, minute: Int): ZonedDateTime {
        return ZonedDateTime.of(
            LocalDate.of(2022, 1, day),
            LocalTime.of(hour, minute, 0),
            ZoneId.of("UTC")
        )
    }
}

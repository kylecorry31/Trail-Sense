package com.kylecorry.trail_sense.shared.views.chart

import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.views.chart.label.BarChartLabelFormatter
import java.time.LocalDate
import java.time.Month
import java.time.Year
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/**
 * An x axis for a year, where the middle of each month is at the month's number (January is 0.5 to 1.5)
 */
object MonthChartAxis {

    private const val HALF_MONTH = 0.5f

    fun configure(chart: Chart) {
        val formatter = FormatService.getInstance(chart.context)
        val monthEdgeAndCenterCount = Month.entries.size * 2 + 1
        chart.configureXAxis(
            labelCount = monthEdgeAndCenterCount,
            drawGridLines = false,
            labelFormatter = BarChartLabelFormatter(
                chart,
                listOf(
                    Month.entries.associate { it.value to formatter.formatMonth(it, true) },
                    Month.entries.associate {
                        it.value to it.getDisplayName(TextStyle.NARROW, Locale.getDefault())
                    }
                )
            ),
            minimum = Month.JANUARY.value - HALF_MONTH,
            maximum = Month.DECEMBER.value + HALF_MONTH
        )
    }

    fun getPosition(date: LocalDate): Float {
        val monthStart = date.monthValue - HALF_MONTH
        return monthStart + (date.dayOfMonth - 0.5f) / date.lengthOfMonth()
    }

    /**
     * @param position the position on the axis, positions before or after the year use the first or last day
     */
    fun getDate(position: Float, year: Int): LocalDate {
        if (position < Month.JANUARY.value - HALF_MONTH) {
            return LocalDate.ofYearDay(year, 1)
        }
        if (position >= Month.DECEMBER.value + HALF_MONTH) {
            return LocalDate.ofYearDay(year, Year.of(year).length())
        }
        val monthsFromStart = position - HALF_MONTH
        val month = YearMonth.of(year, monthsFromStart.toInt() + 1)
        val monthFraction = monthsFromStart - monthsFromStart.toInt()
        return month.atDay((monthFraction * month.lengthOfMonth()).toInt() + 1)
    }
}

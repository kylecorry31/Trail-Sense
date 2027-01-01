package com.kylecorry.trail_sense.tools.climate.ui

import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.andromeda.views.chart.data.BoundsChartLayer
import com.kylecorry.andromeda.views.chart.data.LineChartLayer
import com.kylecorry.andromeda.views.chart.data.ScatterChartLayer
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.units.Temperature
import com.kylecorry.sol.units.TemperatureUnits
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.colors.AppColor
import com.kylecorry.trail_sense.shared.views.chart.ChartSlideListener
import com.kylecorry.trail_sense.shared.views.chart.ChartStyle
import com.kylecorry.trail_sense.shared.views.chart.DottedYAxis
import com.kylecorry.trail_sense.shared.views.chart.MonthChartAxis
import com.kylecorry.trail_sense.shared.views.chart.RoundedChartRange
import com.kylecorry.trail_sense.shared.views.chart.data.BelowFreezingChartLayer
import com.kylecorry.trail_sense.shared.views.chart.data.MarkerChartLayer
import java.time.LocalDate


class YearlyTemperatureRangeChart(
    private val chart: Chart,
    private val marker: MarkerChartLayer,
    onDateClick: (LocalDate) -> Unit
) {

    private var year: Int = LocalDate.now().year

    private val formatter = FormatService.getInstance(chart.context)

    private val yAxis = DottedYAxis(chart)

    private val lowLine = LineChartLayer(emptyList(), AppColor.Blue.color, ChartStyle.LINE_THICKNESS_DP)

    private val highLine = LineChartLayer(emptyList(), AppColor.Red.color, ChartStyle.LINE_THICKNESS_DP)

    private val rangeArea = BoundsChartLayer(
        emptyList(),
        emptyList(),
        AppColor.Red.color.withAlpha(ChartStyle.FILL_ALPHA)
    )

    private val lowHighlight = ScatterChartLayer(emptyList(), AppColor.Blue.color, ChartStyle.POINT_DIAMETER_DP)

    private val highHighlight = ScatterChartLayer(emptyList(), AppColor.Red.color, ChartStyle.POINT_DIAMETER_DP)

    init {
        chart.setOnTouchListener(ChartSlideListener(chart) {
            onDateClick(MonthChartAxis.getDate(it, year))
        })
    }

    fun plot(
        data: List<Pair<LocalDate, Range<Temperature>>>,
        units: TemperatureUnits,
        selected: LocalDate
    ) {
        year = selected.year
        val lows = data.map {
            Vector2(MonthChartAxis.getPosition(it.first), it.second.start.convertTo(units).value)
        }
        val highs = data.map {
            Vector2(MonthChartAxis.getPosition(it.first), it.second.end.convertTo(units).value)
        }
        val range = RoundedChartRange.of(
            (lows + highs).map { it.y },
            margin = 5f,
            minimumRange = if (units == TemperatureUnits.Fahrenheit) 60f else 35f
        )
        yAxis.configure(range) { formatter.formatDegrees(it) }
        MonthChartAxis.configure(chart)
        lowLine.data = lows
        highLine.data = highs
        rangeArea.lower = lows
        rangeArea.upper = highs

        val selectedPosition = MonthChartAxis.getPosition(selected)
        lowHighlight.data = lows.filter { it.x == selectedPosition }
        highHighlight.data = highs.filter { it.x == selectedPosition }
        marker.data = highHighlight.data

        val belowFreezing = BelowFreezingChartLayer(chart.context, units)
        belowFreezing.data = lows
        chart.plot(yAxis.grid, belowFreezing, rangeArea, marker, lowLine, highLine, lowHighlight, highHighlight)
    }
}

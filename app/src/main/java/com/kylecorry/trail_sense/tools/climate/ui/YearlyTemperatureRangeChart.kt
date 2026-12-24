package com.kylecorry.trail_sense.tools.climate.ui

import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.andromeda.views.chart.data.FullAreaChartLayer
import com.kylecorry.andromeda.views.chart.data.LineChartLayer
import com.kylecorry.andromeda.views.chart.data.ScatterChartLayer
import com.kylecorry.andromeda.views.chart.data.TextChartLayer
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.units.Temperature
import com.kylecorry.sol.units.TemperatureUnits
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.colors.AppColor
import com.kylecorry.trail_sense.shared.views.chart.MonthChartAxis
import com.kylecorry.trail_sense.shared.views.chart.data.MarkerChartLayer
import java.time.LocalDate
import java.time.Month


class YearlyTemperatureRangeChart(
    private val chart: Chart,
    private val marker: MarkerChartLayer
) {

    private val lowLine = LineChartLayer(emptyList(), AppColor.Blue.color, 2.5f)

    private val highLine = LineChartLayer(emptyList(), AppColor.Red.color, 2.5f)

    private val lowHighlight = ScatterChartLayer(emptyList(), AppColor.Blue.color, 6f)

    private val highHighlight = ScatterChartLayer(emptyList(), AppColor.Red.color, 6f)

    private val freezingArea = FullAreaChartLayer(
        0f,
        -100f,
        AppColor.Blue.color.withAlpha(50)
    )

    private val freezingLabel = TextChartLayer(
        chart.context.getString(R.string.freezing),
        Vector2(0f, 0f),
        Resources.androidTextColorSecondary(chart.context),
        12f,
        TextChartLayer.TextVerticalPosition.Bottom
    )

    fun plot(
        data: List<Pair<LocalDate, Range<Temperature>>>,
        units: TemperatureUnits,
        selected: LocalDate
    ) {
        val freezing = Temperature.celsius(0f).convertTo(units).value
        val lows = data.map {
            Vector2(MonthChartAxis.getPosition(it.first), it.second.start.convertTo(units).value)
        }
        val highs = data.map {
            Vector2(MonthChartAxis.getPosition(it.first), it.second.end.convertTo(units).value)
        }
        val range = Chart.getYRange(lows + highs, 5f, 10f)
        chart.configureYAxis(
            labelCount = 0,
            drawGridLines = false,
            minimum = range.start,
            maximum = range.end
        )
        MonthChartAxis.configure(chart)
        freezingArea.top = freezing
        freezingArea.bottom = range.start
        val yearMiddle = (Month.JANUARY.value + Month.DECEMBER.value) / 2f
        val labelMargin = (range.end - range.start) * 0.03f
        freezingLabel.position = Vector2(yearMiddle, range.start + labelMargin)
        lowLine.data = lows
        highLine.data = highs

        val selectedPosition = MonthChartAxis.getPosition(selected)
        lowHighlight.data = lows.filter { it.x == selectedPosition }
        highHighlight.data = highs.filter { it.x == selectedPosition }
        marker.data = highHighlight.data

        val freezingLayers = if (freezing > range.start) {
            listOf(freezingArea, freezingLabel)
        } else {
            emptyList()
        }
        chart.plot(
            freezingLayers + listOf(marker, lowLine, highLine, lowHighlight, highHighlight)
        )
    }
}

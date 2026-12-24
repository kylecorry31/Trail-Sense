package com.kylecorry.trail_sense.tools.weather.ui.charts

import android.view.ViewGroup
import androidx.core.view.updateLayoutParams
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.andromeda.views.chart.data.ChartLayer
import com.kylecorry.andromeda.views.chart.data.LineChartLayer
import com.kylecorry.andromeda.views.chart.data.ScatterChartLayer
import com.kylecorry.andromeda.views.chart.label.ChartLabelFormatter
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.time.Time.hoursUntil
import com.kylecorry.sol.units.Reading
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.CustomUiUtils.getPrimaryColor
import com.kylecorry.trail_sense.shared.views.chart.data.MarkerChartLayer
import com.kylecorry.trail_sense.shared.views.chart.label.HourChartLabelFormatter

class WeatherHistoryChart(private val chart: Chart, private val marker: MarkerChartLayer) {

    private val color = Resources.getPrimaryColor(chart.context)
    private val line = LineChartLayer(emptyList(), color, 2.5f)
    private val highlight = ScatterChartLayer(emptyList(), color, 6f)

    init {
        // WHY: The chart keeps a margin around its data but not its y axis labels, so they'd stick out past the text around it
        chart.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            marginStart = Resources.dp(chart.context, 8f).toInt()
        }
        chart.emptyText = chart.context.getString(R.string.no_data)
    }

    fun plot(
        readings: List<Reading<Float>>,
        selected: Reading<Float>,
        yRange: Range<Float>,
        yLabelFormatter: ChartLabelFormatter,
        background: ChartLayer? = null
    ) {
        val startTime = readings.first().time
        chart.configureXAxis(
            minimum = 0f,
            maximum = startTime.hoursUntil(readings.last().time) * ROOM_FOR_LATEST_POINT,
            labelCount = 5,
            drawGridLines = false,
            labelFormatter = HourChartLabelFormatter(chart.context) { startTime }
        )
        chart.configureYAxis(
            minimum = yRange.start,
            maximum = yRange.end,
            labelCount = 3,
            drawGridLines = true,
            labelFormatter = yLabelFormatter
        )
        line.data = Chart.getDataFromReadings(readings, startTime) { it }
        highlight.data = listOf(Vector2(startTime.hoursUntil(selected.time), selected.value))
        marker.data = highlight.data
        chart.plot(listOfNotNull(background, marker, line, highlight))
    }

    fun clear() {
        chart.configureXAxis(labelCount = 0, drawGridLines = false)
        chart.configureYAxis(labelCount = 0, drawGridLines = false)
        chart.plot()
    }

    private companion object {
        const val ROOM_FOR_LATEST_POINT = 1.02f
    }
}

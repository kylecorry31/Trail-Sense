package com.kylecorry.trail_sense.tools.weather.ui.charts

import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.andromeda.views.chart.data.LineChartLayer
import com.kylecorry.andromeda.views.chart.data.ScatterChartLayer
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.time.Time.hoursUntil
import com.kylecorry.sol.units.Reading
import com.kylecorry.sol.units.TemperatureUnits
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.CustomUiUtils.getPrimaryColor
import com.kylecorry.trail_sense.shared.views.chart.ChartStyle
import com.kylecorry.trail_sense.shared.views.chart.DottedYAxis
import com.kylecorry.trail_sense.shared.views.chart.data.BelowFreezingChartLayer
import com.kylecorry.trail_sense.shared.views.chart.data.MarkerChartLayer
import com.kylecorry.trail_sense.shared.views.chart.label.HourChartLabelFormatter

class WeatherHistoryChart(private val chart: Chart, private val marker: MarkerChartLayer) {

    private val yAxis = DottedYAxis(chart)
    private val color = Resources.getPrimaryColor(chart.context)
    private val line = LineChartLayer(emptyList(), color, ChartStyle.LINE_THICKNESS_DP)
    private val highlight = ScatterChartLayer(emptyList(), color, ChartStyle.POINT_DIAMETER_DP)

    init {
        chart.emptyText = chart.context.getString(R.string.no_data)
    }

    /**
     * @param temperatureUnits the units of the readings if they are temperatures, otherwise null
     */
    fun plot(
        readings: List<Reading<Float>>,
        selected: Reading<Float>?,
        yRange: Range<Float>,
        formatYLabel: (value: Float) -> String,
        temperatureUnits: TemperatureUnits? = null
    ) {
        val startTime = readings.first().time
        chart.configureXAxis(
            minimum = 0f,
            maximum = startTime.hoursUntil(readings.last().time) * ROOM_FOR_LATEST_POINT,
            labelCount = 5,
            drawGridLines = false,
            labelFormatter = HourChartLabelFormatter(chart.context) { startTime }
        )
        yAxis.configure(yRange, formatYLabel)
        line.data = Chart.getDataFromReadings(readings, startTime) { it }
        highlight.data = listOfNotNull(selected?.let { Vector2(startTime.hoursUntil(it.time), it.value) })
        marker.data = highlight.data
        val belowFreezing = temperatureUnits?.let { BelowFreezingChartLayer(chart.context, it) }
        belowFreezing?.data = line.data
        chart.plot(listOfNotNull(yAxis.grid, belowFreezing, marker, line, highlight))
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

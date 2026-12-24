package com.kylecorry.trail_sense.tools.weather.ui.charts

import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.andromeda.views.chart.data.LineChartLayer
import com.kylecorry.sol.units.Reading
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.CustomUiUtils.getPrimaryColor
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.colors.AppColor
import com.kylecorry.trail_sense.shared.views.chart.ChartStyle
import com.kylecorry.trail_sense.shared.views.chart.DottedYAxis
import com.kylecorry.trail_sense.shared.views.chart.RoundedChartRange
import com.kylecorry.trail_sense.shared.views.chart.data.BelowFreezingChartLayer
import com.kylecorry.trail_sense.shared.views.chart.label.HourChartLabelFormatter
import java.time.Instant


class TemperatureChart(private val chart: Chart, showFreezing: Boolean = true) {

    private val formatter = FormatService.getInstance(chart.context)
    private val yAxis = DottedYAxis(chart)
    private val color = Resources.getPrimaryColor(chart.context)
    private var startTime = Instant.now()

    private val rawLine = LineChartLayer(
        emptyList(),
        AppColor.Gray.color.withAlpha(50)
    )

    private val line = LineChartLayer(
        emptyList(),
        color,
        ChartStyle.LINE_THICKNESS_DP
    )

    private val belowFreezing = BelowFreezingChartLayer(
        chart.context,
        UserPreferences(chart.context).temperatureUnits
    )

    init {
        chart.configureXAxis(
            labelCount = 5,
            drawGridLines = false,
            labelFormatter = HourChartLabelFormatter(chart.context) { startTime }
        )
        chart.emptyText = chart.context.getString(R.string.no_data)
        if (showFreezing) {
            chart.plot(yAxis.grid, belowFreezing, rawLine, line)
        } else {
            chart.plot(yAxis.grid, rawLine, line)
        }

        chart.setShouldRerenderEveryCycle(false)
    }

    fun plot(data: List<Reading<Float>>, raw: List<Reading<Float>>? = null) {
        startTime = data.firstOrNull()?.time ?: Instant.now()
        val values = Chart.getDataFromReadings(data, startTime) { it }
        val range = RoundedChartRange.of(values.map { it.y }, margin = 5f, minimumRange = 10f)
        yAxis.configure(range) { formatter.formatDegrees(it) }

        if (raw != null) {
            rawLine.data = Chart.getDataFromReadings(raw, startTime) {
                it
            }
        } else {
            rawLine.data = emptyList()
        }

        line.data = values
        belowFreezing.data = values

        chart.invalidate()
    }
}

package com.kylecorry.trail_sense.tools.battery.ui

import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.andromeda.views.chart.data.AreaChartLayer
import com.kylecorry.sol.units.Reading
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.CustomUiUtils.getPrimaryColor
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.views.chart.ChartStyle
import com.kylecorry.trail_sense.shared.views.chart.DottedYAxis
import com.kylecorry.trail_sense.tools.battery.domain.BatteryReading

class BatteryChart(private val chart: Chart) {

    private val yAxis = DottedYAxis(chart)

    init {
        val formatter = FormatService.getInstance(chart.context)
        yAxis.configureFromZero(100f) { formatter.formatPercentage(it) }

        chart.configureXAxis(
            labelCount = 0,
            drawGridLines = false
        )

        chart.emptyText = chart.context.getString(R.string.no_data)

        chart.setShouldRerenderEveryCycle(false)
    }

    fun plot(readings: List<BatteryReading>, showCapacity: Boolean = false) {
        val data = Chart.getDataFromReadings(readings.map {
            Reading(
                if (showCapacity) it.capacity else it.percent,
                it.time
            )
        }) {
            it
        }

        val color = Resources.getPrimaryColor(chart.context)

        chart.plot(
            yAxis.grid,
            AreaChartLayer(
                data,
                color,
                color.withAlpha(ChartStyle.FILL_ALPHA),
                lineThickness = ChartStyle.LINE_THICKNESS_DP
            )
        )

        chart.invalidate()
    }

}

package com.kylecorry.trail_sense.tools.field_guide.ui

import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.andromeda.views.chart.data.HistogramChartLayer
import com.kylecorry.sol.math.Vector2
import com.kylecorry.trail_sense.shared.CustomUiUtils.getPrimaryColor
import com.kylecorry.trail_sense.tools.climate.ui.MonthChartLabelFormatter
import java.time.Month
import kotlin.math.ceil

class MonthlySightingsChart(private val chart: Chart) {

    private val bars = HistogramChartLayer(
        emptyList(),
        Resources.getPrimaryColor(chart.context),
        width = 0.6f
    )

    init {
        chart.configureXAxis(
            labelCount = 14,
            drawGridLines = false,
            labelFormatter = MonthChartLabelFormatter(chart.context),
            minimum = 0f,
            maximum = 13f
        )
        chart.plot(bars)
        chart.setShouldRerenderEveryCycle(false)
    }

    fun plot(sightingCounts: Map<Month, Int>) {
        chart.configureYAxis(
            labelCount = Y_LABEL_COUNT,
            drawGridLines = true,
            minimum = 0f,
            maximum = getWholeNumberAxisMaximum(sightingCounts.values.maxOrNull() ?: 0)
        )
        bars.data = sightingCounts.map { (month, count) ->
            Vector2(month.value.toFloat(), count.toFloat())
        }
        chart.invalidate()
    }

    private fun getWholeNumberAxisMaximum(maximumCount: Int): Float {
        val intervals = Y_LABEL_COUNT - 1
        return ceil(maximumCount.coerceAtLeast(1) / intervals.toFloat()) * intervals
    }

    companion object {
        private const val Y_LABEL_COUNT = 5
    }
}

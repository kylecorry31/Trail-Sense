package com.kylecorry.trail_sense.tools.field_guide.ui

import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.sol.math.Vector2
import com.kylecorry.trail_sense.shared.CustomUiUtils.getPrimaryColor
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.views.chart.data.BarChartLayer
import com.kylecorry.trail_sense.shared.views.chart.label.BarChartLabelFormatter
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

class MonthlySightingsChart(private val chart: Chart) {

    private val formatter = FormatService.getInstance(chart.context)

    private val bars = BarChartLayer(
        emptyList(),
        valueColor = Resources.getPrimaryColor(chart.context),
        placeholderColor = Resources.androidTextColorPrimary(chart.context).withAlpha(50)
    )

    init {
        val barEdgeAndCenterCount = Month.entries.size * 2 + 1
        chart.configureXAxis(
            labelCount = barEdgeAndCenterCount,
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
            minimum = Month.JANUARY.value - 0.5f,
            maximum = Month.DECEMBER.value + 0.5f
        )
        chart.plot(bars)
        chart.setShouldRerenderEveryCycle(false)
    }

    fun plot(sightingCounts: Map<Month, Int>) {
        chart.configureYAxis(
            labelCount = 0,
            drawGridLines = false,
            minimum = 0f,
            maximum = (sightingCounts.values.maxOrNull() ?: 1).toFloat()
        )
        bars.data = Month.entries.map { month ->
            Vector2(month.value.toFloat(), (sightingCounts[month] ?: 0).toFloat())
        }
        chart.invalidate()
    }
}

package com.kylecorry.trail_sense.tools.field_guide.ui

import com.google.android.material.color.MaterialColors
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.sol.math.Vector2
import com.kylecorry.trail_sense.shared.CustomUiUtils.getPrimaryColor
import com.kylecorry.trail_sense.shared.views.chart.MonthChartAxis
import com.kylecorry.trail_sense.shared.views.chart.data.BarChartLayer
import java.time.Month
import com.google.android.material.R as MaterialR

class MonthlySightingsChart(private val chart: Chart) {

    private val bars = BarChartLayer(
        emptyList(),
        valueColor = Resources.getPrimaryColor(chart.context),
        placeholderColor = MaterialColors.getColor(chart, MaterialR.attr.colorOutlineVariant)
    )

    init {
        MonthChartAxis.configure(chart)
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

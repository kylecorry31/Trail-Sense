package com.kylecorry.trail_sense.tools.climate.ui

import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.andromeda.views.chart.data.LineChartLayer
import com.kylecorry.andromeda.views.chart.data.ScatterChartLayer
import com.kylecorry.sol.math.Vector2
import com.kylecorry.trail_sense.shared.views.chart.MonthChartAxis
import com.kylecorry.trail_sense.shared.views.chart.data.MarkerChartLayer
import java.time.LocalDate
import kotlin.math.max

class YearlyClimateChart(
    private val chart: Chart,
    private val marker: MarkerChartLayer
) {

    private val color = Resources.androidTextColorPrimary(chart.context)

    private val line = LineChartLayer(emptyList(), color, 2.5f)

    private val highlight = ScatterChartLayer(emptyList(), color, 6f)

    /**
     * @param maximum the top of the y axis, or null to fit the data
     */
    fun plot(
        data: List<Pair<LocalDate, Float>>,
        selected: LocalDate,
        maximum: Float? = null
    ) {
        val values = data.map { Vector2(MonthChartAxis.getPosition(it.first), it.second) }
        chart.configureYAxis(
            labelCount = 0,
            drawGridLines = false,
            minimum = 0f,
            maximum = maximum ?: getFittedMaximum(values)
        )
        MonthChartAxis.configure(chart)
        line.data = values

        val selectedPosition = MonthChartAxis.getPosition(selected)
        highlight.data = values.filter { it.x == selectedPosition }
        marker.data = highlight.data
        chart.plot(marker, line, highlight)
    }

    private fun getFittedMaximum(values: List<Vector2>): Float {
        val headroom = 1.2f
        return max((values.maxOfOrNull { it.y } ?: 0f) * headroom, 1f)
    }
}

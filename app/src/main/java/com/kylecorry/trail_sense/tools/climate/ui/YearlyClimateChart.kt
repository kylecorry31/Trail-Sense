package com.kylecorry.trail_sense.tools.climate.ui

import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.andromeda.views.chart.data.AreaChartLayer
import com.kylecorry.andromeda.views.chart.data.ScatterChartLayer
import com.kylecorry.sol.math.Vector2
import com.kylecorry.trail_sense.shared.views.chart.ChartStyle
import com.kylecorry.trail_sense.shared.views.chart.DottedYAxis
import com.kylecorry.trail_sense.shared.views.chart.MonthChartAxis
import com.kylecorry.trail_sense.shared.views.chart.data.MarkerChartLayer
import java.time.LocalDate
import kotlin.math.max

class YearlyClimateChart(
    private val chart: Chart,
    private val marker: MarkerChartLayer
) {

    private val yAxis = DottedYAxis(chart)

    private val color = Resources.androidTextColorPrimary(chart.context)

    private val line = AreaChartLayer(
        emptyList(),
        color,
        color.withAlpha(ChartStyle.FILL_ALPHA),
        lineThickness = ChartStyle.LINE_THICKNESS_DP
    )

    private val highlight = ScatterChartLayer(emptyList(), color, ChartStyle.POINT_DIAMETER_DP)

    /**
     * @param minimumTop the lowest value that the top of the y axis can have
     */
    fun plot(
        data: List<Pair<LocalDate, Float>>,
        selected: LocalDate,
        minimumTop: Float,
        formatLabel: (value: Float) -> String
    ) {
        val values = data.map { Vector2(MonthChartAxis.getPosition(it.first), it.second) }
        yAxis.configureFromZero(max(values.maxOfOrNull { it.y } ?: 0f, minimumTop), formatLabel)
        MonthChartAxis.configure(chart)
        line.data = values

        val selectedPosition = MonthChartAxis.getPosition(selected)
        highlight.data = values.filter { it.x == selectedPosition }
        marker.data = highlight.data
        chart.plot(yAxis.grid, marker, line, highlight)
    }
}

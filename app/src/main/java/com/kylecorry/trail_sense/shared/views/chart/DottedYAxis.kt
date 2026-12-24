package com.kylecorry.trail_sense.shared.views.chart

import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.andromeda.views.chart.label.ChartLabelFormatter
import com.kylecorry.sol.math.Range
import com.kylecorry.trail_sense.shared.views.chart.data.DottedGridChartLayer

class DottedYAxis(private val chart: Chart) {

    /**
     * This needs to be plotted, behind the data
     */
    val grid = DottedGridChartLayer(chart.context)

    init {
        chart.configureYAxis(labelCount = 0, drawGridLines = false)
    }

    fun configure(range: Range<Float>, formatLabel: (value: Float) -> String) {
        chart.configureYAxis(
            minimum = range.start,
            maximum = range.end,
            labelCount = LABEL_COUNT,
            drawGridLines = false,
            labelFormatter = object : ChartLabelFormatter {
                override fun format(value: Float): String = formatLabel(value)
            }
        )
        grid.horizontalLineCount = LABEL_COUNT
    }

    /**
     * @param maximum the highest value to include, must be greater than 0
     */
    fun configureFromZero(maximum: Float, formatLabel: (value: Float) -> String) {
        configure(RoundedChartRange.fromZero(maximum), formatLabel)
    }

    private companion object {
        const val LABEL_COUNT = 3
    }
}

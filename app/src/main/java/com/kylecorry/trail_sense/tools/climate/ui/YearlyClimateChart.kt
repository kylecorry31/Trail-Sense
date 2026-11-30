package com.kylecorry.trail_sense.tools.climate.ui

import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.andromeda.views.chart.data.AreaChartLayer
import com.kylecorry.andromeda.views.chart.data.LineChartLayer
import com.kylecorry.andromeda.views.chart.data.ScatterChartLayer
import com.kylecorry.andromeda.views.chart.data.TextChartLayer
import com.kylecorry.sol.math.Vector2
import com.kylecorry.trail_sense.shared.CustomUiUtils.getPrimaryColor
import java.time.LocalDate
import java.time.Month
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

class YearlyClimateChart(
    private val chart: Chart,
    private val onClick: (date: LocalDate) -> Unit
) {

    private var year = 2000

    private val color = Resources.getPrimaryColor(chart.context)

    private val area = AreaChartLayer(emptyList(), color, color.withAlpha(50))

    // WHY: AreaChartLayer does not report taps, so a line on top of it handles them
    private val line = LineChartLayer(emptyList(), color) {
        onClick(LocalDate.ofYearDay(year, it.x.toInt()))
        true
    }

    private val highlight = ScatterChartLayer(
        emptyList(),
        Resources.androidTextColorPrimary(chart.context),
        8f
    )

    private val monthLabels = Month.entries.associateWith {
        TextChartLayer(
            "",
            Vector2(0f, 0f),
            Resources.androidTextColorSecondary(chart.context),
            10f,
            TextChartLayer.TextVerticalPosition.Bottom,
            TextChartLayer.TextHorizontalPosition.Center
        )
    }

    init {
        chart.configureXAxis(
            labelCount = 5,
            drawGridLines = true,
            labelFormatter = DayOfYearChartLabelFormatter(chart.context, year)
        )
        chart.configureYAxis(labelCount = Y_LABEL_COUNT, drawGridLines = true)
        chart.plot(listOf(area, line, highlight) + monthLabels.values)
        chart.setShouldRerenderEveryCycle(false)
    }

    fun highlight(date: LocalDate) {
        val x = date.dayOfYear
        highlight.data = listOfNotNull(line.data.firstOrNull { it.x.toInt() == x })
        chart.invalidate()
    }

    /**
     * @param labels text drawn just above the line at the middle of each month
     * @param maximum the top of the y axis, or null to fit the data and labels
     */
    fun plot(
        data: List<Pair<LocalDate, Float>>,
        labels: Map<Month, String> = emptyMap(),
        maximum: Float? = null
    ) {
        year = data.firstOrNull()?.first?.year ?: 2000
        val values = data.map { Vector2(it.first.dayOfYear.toFloat(), it.second) }
        val yMaximum = maximum ?: getFittedMaximum(values)
        chart.configureYAxis(
            labelCount = Y_LABEL_COUNT,
            drawGridLines = true,
            minimum = 0f,
            maximum = yMaximum
        )
        chart.configureXAxis(
            labelCount = 5,
            drawGridLines = true,
            labelFormatter = DayOfYearChartLabelFormatter(chart.context, year)
        )
        monthLabels.forEach { (month, label) ->
            val x = LocalDate.of(year, month, 15).dayOfYear.toFloat()
            val lineTop = values
                .filter { abs(it.x - x) <= LABEL_HALF_WIDTH_DAYS }
                .maxOfOrNull { it.y } ?: 0f
            label.text = labels[month] ?: ""
            label.position = Vector2(x, lineTop + yMaximum * LABEL_GAP)
        }
        area.data = values
        line.data = values
        chart.invalidate()
    }

    private fun getFittedMaximum(values: List<Vector2>): Float {
        val labelRoom = 1.3f
        val maximum = max((values.maxOfOrNull { it.y } ?: 0f) * labelRoom, 1f)
        return ceil(maximum / (Y_LABEL_COUNT - 1)) * (Y_LABEL_COUNT - 1)
    }

    companion object {
        private const val Y_LABEL_COUNT = 5
        private const val LABEL_HALF_WIDTH_DAYS = 10
        private const val LABEL_GAP = 0.04f
    }
}

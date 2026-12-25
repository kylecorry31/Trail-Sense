package com.kylecorry.trail_sense.tools.pedometer.ui

import com.google.android.material.color.MaterialColors
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.andromeda.views.chart.label.NumberChartLabelFormatter
import com.kylecorry.sol.math.Vector2
import com.kylecorry.trail_sense.shared.CustomUiUtils.getPrimaryColor
import com.kylecorry.trail_sense.shared.views.chart.ChartSlideListener
import com.kylecorry.trail_sense.shared.views.chart.DottedYAxis
import com.kylecorry.trail_sense.shared.views.chart.data.BarChartLayer
import com.kylecorry.trail_sense.shared.views.chart.label.HourChartLabelFormatter
import com.kylecorry.trail_sense.tools.pedometer.domain.HourlyStepCount
import java.time.Instant
import com.google.android.material.R as MaterialR

class HourlyStepsChart(
    private val chart: Chart,
    private val onSelect: (hourlyStepCount: HourlyStepCount) -> Unit
) {

    private val yAxis = DottedYAxis(chart)

    private var steps = emptyList<HourlyStepCount>()

    private val bars = BarChartLayer(
        emptyList(),
        valueColor = MaterialColors.getColor(chart, MaterialR.attr.colorOutline),
        placeholderColor = MaterialColors.getColor(chart, MaterialR.attr.colorOutlineVariant),
        selectedColor = Resources.getPrimaryColor(chart.context)
    )

    init {
        configureXAxis(hours = 24)
        chart.plot(yAxis.grid, bars)
        chart.setShouldRerenderEveryCycle(false)
        chart.setOnTouchListener(ChartSlideListener(chart) { hour ->
            if (steps.isNotEmpty()) {
                onSelect(steps[hour.toInt().coerceIn(steps.indices)])
            }
        })
    }

    fun highlight(hourlyStepCount: HourlyStepCount?) {
        bars.selected = bars.data.getOrNull(steps.indexOf(hourlyStepCount))
        chart.invalidate()
    }

    fun plot(data: List<HourlyStepCount>) {
        steps = data
        val hourCenter = 0.5f
        val values = data.mapIndexed { index, hourlyStepCount ->
            Vector2(index + hourCenter, hourlyStepCount.steps.toFloat())
        }
        val range = Chart.getYRange(values, 100f, 500f)
        configureXAxis(data.size)
        yAxis.configureFromZero(range.end, NumberChartLabelFormatter()::format)
        bars.data = values
        chart.invalidate()
    }

    private fun configureXAxis(hours: Int) {
        chart.configureXAxis(
            labelCount = 7,
            drawGridLines = false,
            labelFormatter = HourChartLabelFormatter(chart.context) {
                steps.firstOrNull()?.startTime ?: Instant.now()
            },
            minimum = 0f,
            maximum = hours.toFloat()
        )
    }
}

package com.kylecorry.trail_sense.shared.views.chart.label

import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.andromeda.views.chart.label.ChartLabelFormatter
import com.kylecorry.sol.math.Vector2
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

/**
 * @param labelOptions the labels by bar position, in order of preference. The first option where every label fits
 * under its bar is used, or the last option if none fit.
 */
class BarChartLabelFormatter(
    private val chart: Chart,
    private val labelOptions: List<Map<Int, String>>
) : ChartLabelFormatter {

    override fun format(value: Float): String {
        val position = value.roundToInt()
        val isBarCenter = (value - position).absoluteValue < 0.1f
        return if (isBarCenter) getFittingLabels()[position] ?: "" else ""
    }

    private fun getFittingLabels(): Map<Int, String> {
        val barSpacing = chart.toPixel(Vector2(1f, 0f)).x - chart.toPixel(Vector2(0f, 0f)).x
        val maximumWidth = barSpacing - chart.dp(LABEL_GAP_DP)
        return labelOptions.firstOrNull { labels ->
            labels.values.all { chart.textWidth(it) <= maximumWidth }
        } ?: labelOptions.last()
    }

    companion object {
        private const val LABEL_GAP_DP = 4f
    }
}

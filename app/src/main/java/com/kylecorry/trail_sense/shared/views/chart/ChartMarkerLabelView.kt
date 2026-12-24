package com.kylecorry.trail_sense.shared.views.chart

import android.content.Context
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.text.bold
import androidx.core.text.buildSpannedString
import androidx.core.text.color
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.sol.math.Vector2

class ChartMarkerLabelView(context: Context, attrs: AttributeSet?) :
    AppCompatTextView(context, attrs) {

    fun show(name: String, value: String) {
        text = buildSpannedString {
            color(Resources.androidTextColorSecondary(context)) {
                append(name)
            }
            append("  ")
            bold { append(value) }
        }
    }

    /**
     * Centers this on a position in the chart, without going past the chart's sides or, when there's room, covering
     * the y axis labels. The chart and this must have the same parent.
     * @param chartX the x pixel, relative to the chart view
     */
    fun moveTo(chart: Chart, chartX: Float) {
        val dataStart = chart.toPixel(Vector2(chart.xRange.start, chart.yRange.start)).x
        val end = chart.x + chart.width - width
        val start = (chart.x + dataStart - Resources.dp(context, CHART_MARGIN_DP)).coerceAtMost(end)
        x = (chart.x + chartX - width / 2f).coerceIn(start, end)
    }

    private companion object {
        // WHY: The chart keeps this margin around its data and doesn't expose it
        const val CHART_MARGIN_DP = 8f
    }
}

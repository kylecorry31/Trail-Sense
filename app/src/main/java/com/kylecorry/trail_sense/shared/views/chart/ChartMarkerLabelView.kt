package com.kylecorry.trail_sense.shared.views.chart

import android.content.Context
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.text.bold
import androidx.core.text.buildSpannedString
import androidx.core.text.color
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.views.chart.Chart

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
     * Centers this on a position in the chart, without going past the chart's sides. The chart and this must have the
     * same parent.
     * @param chartX the x pixel, relative to the chart view
     */
    fun moveTo(chart: Chart, chartX: Float) {
        val start = chart.x
        val end = (start + chart.width - width).coerceAtLeast(start)
        x = (start + chartX - width / 2f).coerceIn(start, end)
    }
}

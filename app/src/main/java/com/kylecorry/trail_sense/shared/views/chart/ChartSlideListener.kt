package com.kylecorry.trail_sense.shared.views.chart

import android.view.View
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.trail_sense.shared.andromeda_temp.HorizontalDragListener

/**
 * Selects an x value when the user taps the chart or slides horizontally along it. Vertical swipes are left for the
 * parent to scroll.
 * @param onTap called instead of [onSelect] when the user taps
 * @param onSelect called with the x value in chart data coordinates, which can be outside of the chart's x range
 */
class ChartSlideListener(
    chart: Chart,
    onTap: ((x: Float) -> Unit)? = null,
    onSelect: (x: Float) -> Unit
) : View.OnTouchListener by HorizontalDragListener(
    chart,
    onTap = { (onTap ?: onSelect)(chart.toData(it).x) },
    onDrag = { position, _ -> onSelect(chart.toData(position).x) }
)

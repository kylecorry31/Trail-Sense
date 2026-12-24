package com.kylecorry.trail_sense.tools.tides.ui

import android.content.Context
import com.kylecorry.andromeda.canvas.ICanvasDrawer
import com.kylecorry.andromeda.canvas.TextAlign
import com.kylecorry.andromeda.canvas.TextStyle
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.andromeda.views.chart.IChart
import com.kylecorry.andromeda.views.chart.data.BaseChartLayer
import com.kylecorry.sol.math.Vector2

/**
 * @param x the x value of the tide on the chart
 * @param height the formatted height, or null when it isn't known
 */
data class TideLabel(val x: Float, val isHigh: Boolean, val time: String, val height: String?)

/**
 * Labels the high tides above the curve and the low tides below it. The data is the curve.
 */
class TideLabelChartLayer(context: Context) : BaseChartLayer(emptyList(), false) {

    var labels = emptyList<TideLabel>()
        set(value) {
            field = value
            invalidate()
        }

    private var showHeights = true

    private val timeColor = Resources.androidTextColorPrimary(context)
    private val heightColor = Resources.androidTextColorSecondary(context)
    private val timeSize = Resources.sp(context, 15f)
    private val heightSize = Resources.sp(context, 13f)
    private val timeCapHeight = timeSize * 0.75f
    private val heightLineSpacing = heightSize * 1.25f
    private val curveGap = Resources.dp(context, 9f)
    private val labelSpacing = Resources.dp(context, 6f)
    private val edgeGap = Resources.dp(context, 4f)

    /**
     * Hides the heights when they would leave too little room for the curve
     * @param plotHeight the height of the area the curve and labels share, in pixels
     * @return the space to leave above and below the curve, in pixels
     */
    fun fitTo(plotHeight: Float): Float {
        val timePadding = curveGap + timeCapHeight + edgeGap
        val fullPadding = timePadding + heightLineSpacing
        showHeights = labels.any { it.height != null } && plotHeight - 2 * fullPadding >= plotHeight * MIN_CURVE_PERCENT
        return if (showHeights) fullPadding else timePadding
    }

    override fun draw(drawer: ICanvasDrawer, chart: IChart) {
        val curve = data.map { chart.toPixel(it) }
        val (high, low) = labels.partition { it.isHigh }
        drawLabels(drawer, chart, curve, high)
        drawLabels(drawer, chart, curve, low)

        // WHY: The chart draws its own labels with the same drawer
        drawer.textStyle(TextStyle.Normal)
        drawer.opacity(255)
        super.draw(drawer, chart)
    }

    private fun drawLabels(
        drawer: ICanvasDrawer,
        chart: IChart,
        curve: List<PixelCoordinate>,
        labels: List<TideLabel>
    ) {
        if (labels.isEmpty() || curve.isEmpty()) {
            return
        }

        val start = chart.toPixel(Vector2(chart.xRange.start, 0f)).x + edgeGap
        val end = chart.toPixel(Vector2(chart.xRange.end, 0f)).x - edgeGap
        val fullWidths = labels.map { getWidth(drawer, it) }
        val available = end - start - labelSpacing * (labels.size - 1)
        val scale = (available / fullWidths.sum()).coerceAtMost(1f)
        val widths = fullWidths.map { it * scale }
        val lefts = TideLabelPlacement.getLefts(
            labels.map { chart.toPixel(Vector2(it.x, 0f)).x },
            widths,
            start,
            end,
            labelSpacing
        )

        drawer.noStroke()
        drawer.textAlign(TextAlign.Center)
        labels.forEachIndexed { i, label ->
            val left = lefts[i]
            val right = left + widths[i]
            val curveYs = curve.filter { it.x in left..right }.map { it.y }
            val height = label.height.takeIf { showHeights }
            val heightSpacing = if (height == null) 0f else heightLineSpacing * scale
            val timeY = if (label.isHigh) {
                (curveYs.minOrNull() ?: return@forEachIndexed) - curveGap - heightSpacing
            } else {
                (curveYs.maxOrNull() ?: return@forEachIndexed) + curveGap + timeCapHeight * scale
            }

            val center = (left + right) / 2
            setTimeStyle(drawer, scale)
            drawer.fill(timeColor)
            drawer.text(label.time, center, timeY)
            if (height != null) {
                setHeightStyle(drawer, scale)
                drawer.fill(heightColor)
                drawer.text(height, center, timeY + heightSpacing)
            }
        }
    }

    private fun getWidth(drawer: ICanvasDrawer, label: TideLabel): Float {
        setTimeStyle(drawer)
        val timeWidth = drawer.textWidth(label.time)
        setHeightStyle(drawer)
        val heightWidth = label.height?.takeIf { showHeights }?.let(drawer::textWidth) ?: 0f
        return maxOf(timeWidth, heightWidth)
    }

    private fun setTimeStyle(drawer: ICanvasDrawer, scale: Float = 1f) {
        drawer.textStyle(TextStyle.Bold)
        drawer.textSize(timeSize * scale)
    }

    private fun setHeightStyle(drawer: ICanvasDrawer, scale: Float = 1f) {
        drawer.textStyle(TextStyle.Normal)
        drawer.textSize(heightSize * scale)
    }

    private companion object {
        const val MIN_CURVE_PERCENT = 0.35f
    }
}

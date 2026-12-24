package com.kylecorry.trail_sense.tools.metaldetector.ui

import android.content.Context
import android.graphics.DashPathEffect
import android.graphics.Path
import com.kylecorry.andromeda.canvas.ICanvasDrawer
import com.kylecorry.andromeda.canvas.StrokeCap
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.andromeda.views.chart.IChart
import com.kylecorry.andromeda.views.chart.data.BaseChartLayer
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.math.Vector2
import com.kylecorry.trail_sense.shared.colors.AppColor
import com.kylecorry.trail_sense.shared.views.chart.ChartStyle

/**
 * Draws readings and the range they stay in without metal. Readings outside of that range are highlighted.
 */
class MetalReadingChartLayer(context: Context) : BaseChartLayer(emptyList(), false) {

    /**
     * The range without metal, or null when the detector isn't calibrated
     */
    var normalRange: Range<Float>? = null
        set(value) {
            field = value
            invalidate()
        }

    private val lineColor = Resources.androidTextColorPrimary(context)
    private val metalColor = AppColor.Orange.color
    private val rangeColor = lineColor.withAlpha(20)
    private val thresholdColor = lineColor.withAlpha(115)
    private val dash = Resources.dp(context, 6f)
    private val dashes = DashPathEffect(floatArrayOf(dash, dash), 0f)
    private val linePath = Path()
    private val normalRangePath = Path()

    override fun draw(drawer: ICanvasDrawer, chart: IChart) {
        normalRange?.let { drawNormalRange(drawer, chart, it) }
        drawReadings(drawer, chart)
        super.draw(drawer, chart)

        // WHY: Drawing with a translucent color changes the opacity of everything drawn afterward
        drawer.opacity(255)
    }

    private fun drawNormalRange(drawer: ICanvasDrawer, chart: IChart, range: Range<Float>) {
        val topLeft = chart.toPixel(Vector2(chart.xRange.start, range.end))
        val bottomRight = chart.toPixel(Vector2(chart.xRange.end, range.start))
        drawer.noStroke()
        drawer.fill(rangeColor)
        drawer.rect(topLeft.x, topLeft.y, bottomRight.x - topLeft.x, bottomRight.y - topLeft.y)

        drawer.noFill()
        drawer.stroke(thresholdColor)
        drawer.strokeWeight(drawer.dp(1.5f))
        drawer.strokeCap(StrokeCap.Project)
        drawer.pathEffect(dashes)
        drawer.line(topLeft.x, topLeft.y, bottomRight.x, topLeft.y)
        drawer.line(topLeft.x, bottomRight.y, bottomRight.x, bottomRight.y)
        drawer.noPathEffect()
    }

    private fun drawReadings(drawer: ICanvasDrawer, chart: IChart) {
        val latest = data.lastOrNull() ?: return
        updateLinePath(chart)

        val range = normalRange
        if (range == null) {
            drawLine(drawer, lineColor)
        } else {
            updateNormalRangePath(chart, range)
            drawer.push()
            drawer.clip(normalRangePath)
            drawLine(drawer, lineColor)
            drawer.pop()

            drawer.push()
            drawer.clipInverse(normalRangePath)
            drawLine(drawer, metalColor)
            drawer.pop()
        }

        val position = chart.toPixel(latest)
        drawer.noStroke()
        drawer.fill(getColor(latest))
        drawer.circle(position.x, position.y, drawer.dp(ChartStyle.POINT_DIAMETER_DP))
    }

    private fun drawLine(drawer: ICanvasDrawer, color: Int) {
        drawer.noFill()
        drawer.stroke(color)
        drawer.strokeWeight(drawer.dp(ChartStyle.LINE_THICKNESS_DP))
        drawer.strokeCap(StrokeCap.Round)
        drawer.path(linePath)
    }

    private fun updateLinePath(chart: IChart) {
        linePath.rewind()
        data.forEachIndexed { index, point ->
            val position = chart.toPixel(point)
            if (index == 0) {
                linePath.moveTo(position.x, position.y)
            } else {
                linePath.lineTo(position.x, position.y)
            }
        }
    }

    private fun updateNormalRangePath(chart: IChart, range: Range<Float>) {
        val topLeft = chart.toPixel(Vector2(chart.xRange.start, range.end))
        val bottomRight = chart.toPixel(Vector2(chart.xRange.end, range.start))
        normalRangePath.rewind()
        normalRangePath.addRect(topLeft.x, topLeft.y, bottomRight.x, bottomRight.y, Path.Direction.CW)
    }

    private fun getColor(point: Vector2): Int {
        val range = normalRange ?: return lineColor
        return if (point.y <= range.start || point.y >= range.end) metalColor else lineColor
    }
}

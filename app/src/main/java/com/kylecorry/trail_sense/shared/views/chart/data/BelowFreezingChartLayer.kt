package com.kylecorry.trail_sense.shared.views.chart.data

import android.content.Context
import com.kylecorry.andromeda.canvas.ICanvasDrawer
import com.kylecorry.andromeda.canvas.TextAlign
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.andromeda.views.chart.IChart
import com.kylecorry.andromeda.views.chart.data.BaseChartLayer
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.units.Temperature
import com.kylecorry.sol.units.TemperatureUnits
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.colors.AppColor
import kotlin.math.max

/**
 * Shades and labels the part of a temperature chart that is below freezing, if any of the data is freezing. The data
 * is the lowest line on the chart, which the label stays clear of.
 */
class BelowFreezingChartLayer(context: Context, units: TemperatureUnits) : BaseChartLayer(emptyList(), false) {

    private val freezing = Temperature.celsius(0f).convertTo(units).value
    private val label = context.getString(R.string.below_freezing)
    private val bandColor = AppColor.Blue.color.withAlpha(50)
    private val labelColor = Resources.androidTextColorSecondary(context)
    private val labelSize = Resources.sp(context, 12f)
    private val margin = Resources.dp(context, 6f)

    override fun draw(drawer: ICanvasDrawer, chart: IChart) {
        if (data.any { it.y <= freezing }) {
            drawBand(drawer, chart)
        }
        super.draw(drawer, chart)

        // WHY: Drawing with a translucent color changes the opacity of everything drawn afterward
        drawer.opacity(255)
    }

    private fun drawBand(drawer: ICanvasDrawer, chart: IChart) {
        val topLeft = chart.toPixel(Vector2(chart.xRange.start, freezing.coerceAtMost(chart.yRange.end)))
        val bottomRight = chart.toPixel(Vector2(chart.xRange.end, chart.yRange.start))
        drawer.noStroke()
        drawer.fill(bandColor)
        drawer.rect(topLeft.x, topLeft.y, bottomRight.x - topLeft.x, bottomRight.y - topLeft.y)

        drawer.textSize(labelSize)
        val width = drawer.textWidth(label)
        val labelBottom = bottomRight.y - margin
        val labelTop = labelBottom - drawer.textHeight(label) - margin
        if (labelTop < topLeft.y) {
            return
        }

        val line = data.map { chart.toPixel(it) }
        val center = (topLeft.x + bottomRight.x - width) / 2
        val left = topLeft.x + margin
        val right = bottomRight.x - margin - width
        val x = listOf(center, left, right).firstOrNull { isClear(line, it - margin, it + width + margin, labelTop) }
            ?: return
        drawer.textAlign(TextAlign.Left)
        drawer.fill(labelColor)
        drawer.text(label, x, labelBottom)
    }

    private fun isClear(line: List<PixelCoordinate>, start: Float, end: Float, labelTop: Float): Boolean {
        return line.zipWithNext().none { (a, b) -> b.x >= start && a.x <= end && max(a.y, b.y) > labelTop }
    }
}

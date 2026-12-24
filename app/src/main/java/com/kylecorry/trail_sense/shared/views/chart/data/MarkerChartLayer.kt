package com.kylecorry.trail_sense.shared.views.chart.data

import androidx.annotation.ColorInt
import com.kylecorry.andromeda.canvas.ICanvasDrawer
import com.kylecorry.andromeda.views.chart.IChart
import com.kylecorry.andromeda.views.chart.data.BaseChartLayer
import com.kylecorry.sol.math.Vector2

/**
 * Draws a vertical line at the x value of each point
 * @param onDraw called with the x pixel of each line, relative to the chart view
 */
class MarkerChartLayer(
    @ColorInt private val color: Int,
    private val thicknessDp: Float = 1.5f,
    private val onDraw: (x: Float) -> Unit = {}
) : BaseChartLayer(emptyList(), false) {

    override fun draw(drawer: ICanvasDrawer, chart: IChart) {
        drawer.noFill()
        drawer.stroke(color)
        drawer.strokeWeight(drawer.dp(thicknessDp))
        for (point in data) {
            val top = chart.toPixel(Vector2(point.x, chart.yRange.end))
            val bottom = chart.toPixel(Vector2(point.x, chart.yRange.start))
            drawer.line(top.x, top.y, bottom.x, bottom.y)
            onDraw(top.x)
        }
        super.draw(drawer, chart)

        // WHY: Drawing with a translucent color changes the opacity of everything drawn afterward
        drawer.opacity(255)
    }
}

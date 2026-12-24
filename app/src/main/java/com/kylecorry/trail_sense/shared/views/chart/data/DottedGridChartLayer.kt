package com.kylecorry.trail_sense.shared.views.chart.data

import android.content.Context
import android.graphics.DashPathEffect
import android.graphics.Path
import com.kylecorry.andromeda.canvas.ICanvasDrawer
import com.kylecorry.andromeda.canvas.StrokeCap
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.andromeda.views.chart.IChart
import com.kylecorry.andromeda.views.chart.data.BaseChartLayer
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.math.interpolation.Interpolation

class DottedGridChartLayer(
    context: Context,
    horizontalLineCount: Int = 0,
    private val verticalLineCount: Int = 0
) : BaseChartLayer(emptyList(), false) {

    var horizontalLineCount: Int = horizontalLineCount
        set(value) {
            field = value
            invalidate()
        }

    private val color = Resources.androidTextColorPrimary(context).withAlpha(50)
    private val dotSize = Resources.dp(context, 1.2f)

    // WHY: Android doesn't draw dashes with a length of 0, the round cap makes this a dot
    private val dots = DashPathEffect(floatArrayOf(0.01f, Resources.dp(context, 5f)), 0f)
    private val path = Path()

    override fun draw(drawer: ICanvasDrawer, chart: IChart) {
        if (hasChanges) {
            updatePath(chart)
        }
        drawer.noFill()
        drawer.stroke(color)
        drawer.strokeWeight(dotSize)
        drawer.strokeCap(StrokeCap.Round)
        drawer.pathEffect(dots)
        drawer.path(path)
        drawer.noPathEffect()
        super.draw(drawer, chart)

        // WHY: Drawing with a translucent color changes the opacity of everything drawn afterward
        drawer.opacity(255)
    }

    private fun updatePath(chart: IChart) {
        path.rewind()
        val bottomLeft = chart.toPixel(Vector2(chart.xRange.start, chart.yRange.start))
        val topRight = chart.toPixel(Vector2(chart.xRange.end, chart.yRange.end))
        val hasRange = listOf(bottomLeft.x, bottomLeft.y, topRight.x, topRight.y).all { it.isFinite() }
        if (!hasRange) {
            return
        }

        val radius = dotSize / 2
        val left = bottomLeft.x + radius
        val right = topRight.x - radius
        val top = topRight.y + radius
        val bottom = bottomLeft.y - radius
        getPositions(horizontalLineCount, bottom, top).forEach { y ->
            path.moveTo(left, y)
            path.lineTo(right, y)
        }
        getPositions(verticalLineCount, left, right).forEach { x ->
            path.moveTo(x, top)
            path.lineTo(x, bottom)
        }
    }

    private fun getPositions(count: Int, start: Float, end: Float): List<Float> {
        return List(count) { Interpolation.lerp(it / (count - 1f), start, end) }
    }
}

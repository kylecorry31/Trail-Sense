package com.kylecorry.trail_sense.shared.views.chart.data

import androidx.annotation.ColorInt
import com.kylecorry.andromeda.canvas.ICanvasDrawer
import com.kylecorry.andromeda.views.chart.IChart
import com.kylecorry.andromeda.views.chart.data.BaseChartLayer
import com.kylecorry.sol.math.Vector2

class BarChartLayer(
    initialData: List<Vector2>,
    @ColorInt private val valueColor: Int,
    @ColorInt private val placeholderColor: Int,
    @ColorInt private val selectedColor: Int = valueColor,
    private val width: Float = 0.8f,
    private val minimumHeightDp: Float = 3f,
    private val cornerRadiusDp: Float = 3f
) : BaseChartLayer(initialData, false) {

    var selected: Vector2? = null
        set(value) {
            field = value
            invalidate()
        }

    override fun draw(drawer: ICanvasDrawer, chart: IChart) {
        val minimumHeight = drawer.dp(minimumHeightDp)
        val cornerRadius = drawer.dp(cornerRadiusDp)
        drawer.noStroke()
        for (point in data) {
            val topLeft = chart.toPixel(Vector2(point.x - width / 2, point.y))
            val bottomRight = chart.toPixel(Vector2(point.x + width / 2, 0f))
            val height = (bottomRight.y - topLeft.y).coerceAtLeast(minimumHeight)
            val color = when {
                point == selected -> selectedColor
                point.y > 0f -> valueColor
                else -> placeholderColor
            }
            drawer.fill(color)
            drawer.rect(
                topLeft.x,
                bottomRight.y - height,
                bottomRight.x - topLeft.x,
                height,
                cornerRadius
            )
        }
        super.draw(drawer, chart)

        // WHY: Filling with a translucent color changes the opacity of everything drawn afterward
        drawer.opacity(255)
    }
}

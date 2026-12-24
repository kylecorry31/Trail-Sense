package com.kylecorry.trail_sense.tools.paths.ui.drawing

import android.graphics.DashPathEffect
import com.kylecorry.andromeda.canvas.ICanvasDrawer

class DashedPathLineDrawerStrategy : IPathLineDrawerStrategy {
    override fun draw(
        canvasDrawer: ICanvasDrawer,
        color: Int,
        strokeScale: Float,
        block: ICanvasDrawer.() -> Unit
    ) {
        val dotted = DashPathEffect(
            floatArrayOf(12f / strokeScale, 14f / strokeScale), 0f
        )
        canvasDrawer.apply {
            pathEffect(dotted)
            noFill()
            strokeWeight(6f / strokeScale)
            stroke(color)
            block()
        }
    }


}

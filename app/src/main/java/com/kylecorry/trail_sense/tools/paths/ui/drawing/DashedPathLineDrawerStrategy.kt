package com.kylecorry.trail_sense.tools.paths.ui.drawing

import android.graphics.DashPathEffect
import com.kylecorry.andromeda.canvas.ICanvasDrawer

class DashedPathLineDrawerStrategy : IPathLineDrawerStrategy {
    override fun draw(
        canvasDrawer: ICanvasDrawer,
        color: Int,
        strokeScale: Float,
        outline: Float,
        block: ICanvasDrawer.() -> Unit
    ) {
        val dotted = DashPathEffect(
            floatArrayOf((12f + 2 * outline) / strokeScale, (14f - 2 * outline) / strokeScale),
            outline / strokeScale
        )
        canvasDrawer.apply {
            pathEffect(dotted)
            noFill()
            strokeWeight((6f + 2 * outline) / strokeScale)
            stroke(color)
            block()
        }
    }


}

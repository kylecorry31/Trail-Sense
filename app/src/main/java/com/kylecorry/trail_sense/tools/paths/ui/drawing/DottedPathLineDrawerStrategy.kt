package com.kylecorry.trail_sense.tools.paths.ui.drawing

import com.kylecorry.andromeda.canvas.DottedPathEffect
import com.kylecorry.andromeda.canvas.ICanvasDrawer

class DottedPathLineDrawerStrategy : IPathLineDrawerStrategy {
    override fun draw(
        canvasDrawer: ICanvasDrawer,
        color: Int,
        strokeScale: Float,
        outline: Float,
        block: ICanvasDrawer.() -> Unit
    ) {
        val dotted = DottedPathEffect((3f + outline) / strokeScale, 13f / strokeScale)
        canvasDrawer.apply {
            pathEffect(dotted)
            noStroke()
            fill(color)
            block()
        }
    }


}

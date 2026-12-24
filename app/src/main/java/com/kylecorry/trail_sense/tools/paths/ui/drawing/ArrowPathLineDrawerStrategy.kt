package com.kylecorry.trail_sense.tools.paths.ui.drawing

import com.kylecorry.andromeda.canvas.ICanvasDrawer

class ArrowPathLineDrawerStrategy : IPathLineDrawerStrategy {
    override fun draw(
        canvasDrawer: ICanvasDrawer,
        color: Int,
        strokeScale: Float,
        outline: Float,
        block: ICanvasDrawer.() -> Unit
    ) {
        val arrow = ArrowPathEffect(5.5f / strokeScale, 10f / strokeScale, outline = outline / strokeScale)
        canvasDrawer.apply {
            pathEffect(arrow)
            noStroke()
            fill(color)
            block()
        }
    }
}

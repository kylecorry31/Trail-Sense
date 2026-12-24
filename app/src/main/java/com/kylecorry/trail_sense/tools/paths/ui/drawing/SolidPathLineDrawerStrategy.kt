package com.kylecorry.trail_sense.tools.paths.ui.drawing

import com.kylecorry.andromeda.canvas.ICanvasDrawer

class SolidPathLineDrawerStrategy : IPathLineDrawerStrategy {
    override fun draw(
        canvasDrawer: ICanvasDrawer,
        color: Int,
        strokeScale: Float,
        outline: Float,
        block: ICanvasDrawer.() -> Unit
    ) {
        canvasDrawer.apply {
            noPathEffect()
            noFill()
            stroke(color)
            strokeWeight((6f + 2 * outline) / strokeScale)
            block()
        }
    }
}

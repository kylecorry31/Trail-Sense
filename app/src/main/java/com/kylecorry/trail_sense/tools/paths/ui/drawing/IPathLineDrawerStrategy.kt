package com.kylecorry.trail_sense.tools.paths.ui.drawing

import androidx.annotation.ColorInt
import com.kylecorry.andromeda.canvas.ICanvasDrawer

interface IPathLineDrawerStrategy {
    /**
     * @param outline the amount to grow each side of the line by, in the same units as the line before [strokeScale] is applied
     */
    fun draw(
        canvasDrawer: ICanvasDrawer,
        @ColorInt color: Int,
        strokeScale: Float = 1f,
        outline: Float = 0f,
        block: ICanvasDrawer.() -> Unit
    )
}

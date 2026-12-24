package com.kylecorry.trail_sense.tools.paths.ui.drawing

import android.graphics.Path
import android.graphics.PathDashPathEffect

class ArrowPathEffect(size: Float = 6f, advance: Float = 3 * size, phase: Float = 0f, outline: Float = 0f) :
    PathDashPathEffect(
        getArrowPath(size, outline), advance, phase, Style.ROTATE
    ) {

    companion object {
        private const val SQRT_2 = 1.4142135f

        private fun getArrowPath(size: Float, outline: Float): Path {
            val tip = size + SQRT_2 * outline
            val halfHeight = tip + outline
            val path = Path()
            path.moveTo(-outline, -halfHeight)
            path.lineTo(tip, 0f)
            path.lineTo(-outline, halfHeight)
            path.close()
            return path
        }
    }
}

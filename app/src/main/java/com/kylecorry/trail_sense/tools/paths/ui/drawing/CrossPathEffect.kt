package com.kylecorry.trail_sense.tools.paths.ui.drawing

import android.graphics.Path
import android.graphics.PathDashPathEffect

class CrossPathEffect(size: Float = 6f, advance: Float = 3 * size, phase: Float = 0f, outline: Float = 0f) :
    PathDashPathEffect(
        getCrossPath(size, outline), advance, phase, Style.ROTATE
    ) {

    companion object {
        private fun getCrossPath(size: Float, outline: Float): Path {
            val path = Path()

            val thickness = size / 8 + outline
            val rotation = 0.70710677f
            val end = size / 2 + outline * rotation
            val offset = thickness * rotation

            path.moveTo(-end + offset, -end - offset)
            path.lineTo(-end - offset, -end + offset)
            path.lineTo(end - offset, end + offset)
            path.lineTo(end + offset, end - offset)
            path.close()

            path.moveTo(-end - offset, end - offset)
            path.lineTo(-end + offset, end + offset)
            path.lineTo(end + offset, -end + offset)
            path.lineTo(end - offset, -end - offset)
            path.close()

            return path
        }
    }
}

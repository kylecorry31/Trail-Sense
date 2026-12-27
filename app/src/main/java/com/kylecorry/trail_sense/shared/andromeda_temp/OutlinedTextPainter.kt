package com.kylecorry.trail_sense.shared.andromeda_temp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.annotation.ColorInt
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha

class OutlinedTextPainter(context: Context) {

    private val outlineWidth = Resources.dp(context, 3f)
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    /**
     * @param y the vertical center of the text
     */
    fun draw(canvas: Canvas, text: String, x: Float, y: Float, paint: Paint, @ColorInt outlineColor: Int) {
        val baseline = y - (paint.ascent() + paint.descent()) / 2
        outlinePaint.set(paint)
        outlinePaint.color = outlineColor.withAlpha(Color.alpha(paint.color) * OUTLINE_ALPHA / 255)
        outlinePaint.style = Paint.Style.STROKE
        outlinePaint.strokeWidth = outlineWidth
        outlinePaint.strokeJoin = Paint.Join.ROUND
        canvas.drawText(text, x, baseline, outlinePaint)
        canvas.drawText(text, x, baseline, paint)
    }

    private companion object {
        const val OUTLINE_ALPHA = 190
    }
}

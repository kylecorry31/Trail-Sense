package com.kylecorry.trail_sense.shared.andromeda_temp

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import androidx.core.graphics.withTranslation

class IconRowDrawable(private val iconSize: Int, private val gap: Int) : Drawable() {

    var icons: List<Drawable> = emptyList()
        set(value) {
            field = value
            invalidateSelf()
        }

    override fun draw(canvas: Canvas) {
        val width = icons.size * (iconSize + gap) - gap
        val left = bounds.exactCenterX() - width / 2f
        val top = bounds.exactCenterY() - iconSize / 2f
        icons.forEachIndexed { index, icon ->
            canvas.withTranslation(left + index * (iconSize + gap), top) {
                icon.setBounds(0, 0, iconSize, iconSize)
                icon.draw(this)
            }
        }
    }

    override fun setAlpha(alpha: Int) {
        icons.forEach { it.alpha = alpha }
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        icons.forEach { it.colorFilter = colorFilter }
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

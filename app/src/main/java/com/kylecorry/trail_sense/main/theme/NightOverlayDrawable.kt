package com.kylecorry.trail_sense.main.theme

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.drawable.Drawable
import com.kylecorry.trail_sense.shared.ProguardIgnore

class NightOverlayDrawable : Drawable(), ProguardIgnore {

    override fun draw(canvas: Canvas) {
        canvas.drawColor(Color.RED, PorterDuff.Mode.MULTIPLY)
    }

    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

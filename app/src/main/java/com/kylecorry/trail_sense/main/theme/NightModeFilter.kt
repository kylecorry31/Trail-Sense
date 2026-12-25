package com.kylecorry.trail_sense.main.theme

import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.view.View
import com.kylecorry.trail_sense.shared.UserPreferences

fun View.applyNightModeFilter() {
    if (UserPreferences(context).theme != UserPreferences.Theme.Night) {
        return
    }
    val paint = Paint()
    paint.colorFilter = PorterDuffColorFilter(Color.RED, PorterDuff.Mode.MULTIPLY)
    setLayerType(View.LAYER_TYPE_HARDWARE, paint)
}

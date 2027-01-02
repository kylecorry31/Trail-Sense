package com.kylecorry.trail_sense.shared.data

import android.graphics.Rect

// WHY: android.graphics.Rect is an empty stub in unit tests, so elevation reading could not be tested there
/** A region of an image in pixels, where [right] and [bottom] are exclusive */
data class PixelRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width = right - left
    val height = bottom - top

    fun toRect() = Rect(left, top, right, bottom)
}

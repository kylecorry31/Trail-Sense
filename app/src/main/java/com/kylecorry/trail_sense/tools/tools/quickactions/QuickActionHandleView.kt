package com.kylecorry.trail_sense.tools.tools.quickactions

import android.annotation.SuppressLint
import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.appcompat.widget.AppCompatImageButton

class QuickActionHandleView(context: Context, attrs: AttributeSet?) :
    AppCompatImageButton(context, attrs) {

    var viewBelow: View? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val view = viewBelow ?: return super.onTouchEvent(event)
        val copy = MotionEvent.obtain(event)
        copy.offsetLocation(x - view.x, y - view.y)
        view.dispatchTouchEvent(copy)
        copy.recycle()
        return true
    }
}

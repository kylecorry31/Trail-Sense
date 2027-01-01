package com.kylecorry.trail_sense.shared.andromeda_temp

import android.annotation.SuppressLint
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import com.kylecorry.andromeda.core.units.PixelCoordinate
import kotlin.math.abs

/**
 * Reports horizontal drags. Vertical swipes are left for the parent to scroll.
 * @param onTap called with the pixel that was tapped
 * @param onDragEnd called when the user lifts their finger, including after a tap
 * @param onDrag called with the current pixel, which can be outside of the view, and the pixels dragged since the last
 * call, which are positive toward the right
 */
class HorizontalDragListener(
    private val view: View,
    private val onTap: (position: PixelCoordinate) -> Unit = {},
    private val onDragEnd: () -> Unit = {},
    private val onDrag: (position: PixelCoordinate, distance: Float) -> Unit
) : View.OnTouchListener {

    private var isDragging = false

    private val gestureDetector = GestureDetector(
        view.context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean {
                isDragging = false
                return true
            }

            override fun onSingleTapUp(e: MotionEvent): Boolean {
                onTap(PixelCoordinate(e.x, e.y))
                return true
            }

            override fun onScroll(
                e1: MotionEvent?,
                e2: MotionEvent,
                distanceX: Float,
                distanceY: Float
            ): Boolean {
                e1 ?: return false
                if (!isDragging && abs(e2.x - e1.x) > abs(e2.y - e1.y)) {
                    isDragging = true
                    view.parent.requestDisallowInterceptTouchEvent(true)
                }
                if (isDragging) {
                    onDrag(PixelCoordinate(e2.x, e2.y), -distanceX)
                }
                return isDragging
            }
        }
    ).apply {
        setIsLongpressEnabled(false)
        // WHY: While a double tap listener is set, the second of two quick taps is not reported as a single tap
        setOnDoubleTapListener(null)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouch(view: View, event: MotionEvent): Boolean {
        val wasHandled = gestureDetector.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            onDragEnd()
        }
        return wasHandled
    }
}

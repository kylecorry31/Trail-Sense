package com.kylecorry.trail_sense.shared.views.chart

import android.annotation.SuppressLint
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.andromeda.views.chart.Chart
import kotlin.math.abs

/**
 * Selects an x value when the user taps the chart or slides horizontally along it. Vertical swipes are left for the
 * parent to scroll.
 * @param onTap called instead of [onSelect] when the user taps
 * @param onSelect called with the x value in chart data coordinates, which can be outside of the chart's x range
 */
class ChartSlideListener(
    private val chart: Chart,
    private val onTap: ((x: Float) -> Unit)? = null,
    private val onSelect: (x: Float) -> Unit
) : View.OnTouchListener {

    private var isSliding = false

    private val gestureDetector = GestureDetector(
        chart.context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean {
                isSliding = false
                return true
            }

            override fun onSingleTapUp(e: MotionEvent): Boolean {
                (onTap ?: onSelect)(getX(e))
                return true
            }

            override fun onScroll(
                e1: MotionEvent?,
                e2: MotionEvent,
                distanceX: Float,
                distanceY: Float
            ): Boolean {
                e1 ?: return false
                if (!isSliding && abs(e2.x - e1.x) > abs(e2.y - e1.y)) {
                    isSliding = true
                    chart.parent.requestDisallowInterceptTouchEvent(true)
                }
                if (isSliding) {
                    onSelect(getX(e2))
                }
                return isSliding
            }
        }
    ).apply {
        setIsLongpressEnabled(false)
        // WHY: While a double tap listener is set, the second of two quick taps is not reported as a single tap
        setOnDoubleTapListener(null)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouch(view: View, event: MotionEvent): Boolean {
        return gestureDetector.onTouchEvent(event)
    }

    private fun getX(event: MotionEvent): Float {
        return chart.toData(PixelCoordinate(event.x, event.y)).x
    }
}

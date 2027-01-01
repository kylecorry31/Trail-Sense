package com.kylecorry.trail_sense.test_utils.views

import android.graphics.Point
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityEvent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.EventCondition
import com.kylecorry.trail_sense.test_utils.TestUtils.device
import com.kylecorry.trail_sense.test_utils.TestUtils.getMatchingChild

fun TestView.click(
    durationMillis: Long? = null,
    xPercent: Float? = null,
    yPercent: Float? = null
): TestView {

    val point = if (xPercent != null && yPercent != null) {
        val bounds = uiObject.visibleBounds
        Point(
            bounds.left + (bounds.width() * xPercent).toInt(),
            bounds.top + (bounds.height() * yPercent).toInt()
        )
    } else {
        null
    }

    if (point == null) {
        if (durationMillis != null) {
            uiObject.click(durationMillis)
        } else {
            uiObject.click()
        }
    } else {
        if (durationMillis != null) {
            uiObject.click(point, durationMillis)
        } else {
            uiObject.click(point)
        }
    }

    return this
}

fun TestView.dragTo(target: TestView, beforeDrop: (() -> Unit)? = null) {
    val start = uiObject.visibleCenter
    val end = target.uiObject.visibleCenter
    if (beforeDrop == null) {
        device.swipe(start.x, start.y, end.x, end.y, 40)
        return
    }
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    val downTime = SystemClock.uptimeMillis()
    fun send(action: Int, point: Point) {
        val event = MotionEvent.obtain(
            downTime, SystemClock.uptimeMillis(), action, point.x.toFloat(), point.y.toFloat(), 0
        )
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        try {
            check(automation.injectInputEvent(event, true))
        } finally {
            event.recycle()
        }
    }
    send(MotionEvent.ACTION_DOWN, start)
    try {
        send(MotionEvent.ACTION_MOVE, end)
        beforeDrop()
    } finally {
        send(MotionEvent.ACTION_UP, end)
    }
}

fun TestView.longClick(): TestView {
    uiObject.longClick()
    return this
}

fun TestView.input(text: String, checkDescendants: Boolean = false): TestView {
    val field = if (!checkDescendants) {
        uiObject
    } else {
        getMatchingChild(uiObject) {
            it.className == "android.widget.EditText"
        }
    }

    // The text field may not be in the view hierarchy yet, so fail and let the caller retry
    if (field == null) {
        throw AssertionError("No text field found in $uiObject")
    }
    field.text = text

    // Setting the text only logs a warning when it fails (ex. while the view is still being laid out).
    // An empty field reports no text, so clearing it can't be checked this way.
    if (text.isNotEmpty() && field.text != text) {
        throw AssertionError("Unable to set the text of $uiObject to $text")
    }
    return this
}

/**
 * Returns whether anything scrolled, which is false when it is already at the end.
 */
fun TestView.scroll(direction: Direction = Direction.DOWN, percent: Float = 0.5f): Boolean {
    val scrolled = drag(direction, percent)
    Thread.sleep(SCROLL_SETTLE_MILLIS)
    return scrolled
}

fun TestView.scrollToEnd(direction: Direction = Direction.DOWN): TestView {
    while (drag(direction, 1f)) {
    }
    Thread.sleep(SCROLL_SETTLE_MILLIS)
    return this
}

// WHY: UiObject2.scroll waits a full second after every scroll that doesn't reach the end of the list
private fun TestView.drag(direction: Direction, percent: Float): Boolean {
    val area = uiObject.visibleBounds.apply {
        inset((width() * DRAG_MARGIN).toInt(), (height() * DRAG_MARGIN).toInt())
    }
    val dx = (area.width() * percent).toInt()
    val dy = (area.height() * percent).toInt()
    val (start, end) = when (direction) {
        Direction.DOWN -> Point(area.centerX(), area.bottom) to Point(area.centerX(), area.bottom - dy)
        Direction.UP -> Point(area.centerX(), area.top) to Point(area.centerX(), area.top + dy)
        Direction.RIGHT -> Point(area.right, area.centerY()) to Point(area.right - dx, area.centerY())
        Direction.LEFT -> Point(area.left, area.centerY()) to Point(area.left + dx, area.centerY())
    }
    // WHY: Holding at the end point keeps the release from becoming a fling
    val points = arrayOf(start, end, end)
    return device.performActionAndWait(
        { device.swipe(points, DRAG_STEPS) },
        ScrolledCondition(),
        SCROLL_EVENT_TIMEOUT_MILLIS
    )
}

private class ScrolledCondition : EventCondition<Boolean>() {
    private var scrolled = false

    override fun accept(event: AccessibilityEvent): Boolean {
        scrolled = scrolled || event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED
        return scrolled
    }

    override fun getResult(): Boolean = scrolled
}

private const val DRAG_MARGIN = 0.1f
private const val DRAG_STEPS = 10
private const val SCROLL_EVENT_TIMEOUT_MILLIS = 400L
private const val SCROLL_SETTLE_MILLIS = 100L

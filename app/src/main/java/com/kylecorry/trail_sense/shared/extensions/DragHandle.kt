package com.kylecorry.trail_sense.shared.extensions

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.DragEvent
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.view.ViewCompat
import androidx.core.view.ancestors
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import androidx.core.view.children
import androidx.core.view.doOnLayout
import androidx.core.view.doOnNextLayout
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import com.kylecorry.trail_sense.R
import kotlin.math.abs

@SuppressLint("ClickableViewAccessibility")
fun View.bindDragHandle(
    position: Int,
    count: Int,
    up: String,
    down: String,
    onDragging: (Boolean) -> Unit = {},
    move: (Int, Int?) -> Unit
) {
    tag = position
    isEnabled = count > 1
    alpha = if (isEnabled) 1f else 0.4f
    fun bindMove(action: AccessibilityActionCompat, label: String, destination: Int) {
        if (destination in 0 until count) {
            ViewCompat.replaceAccessibilityAction(this, action, label) { _, _ ->
                move(destination, null)
                true
            }
        } else {
            ViewCompat.removeAccessibilityAction(this, action.id)
        }
    }
    bindMove(AccessibilityActionCompat.ACTION_SCROLL_UP, up, position - 1)
    bindMove(AccessibilityActionCompat.ACTION_SCROLL_DOWN, down, position + 1)
    setOnTouchListener { handle, event ->
        if (event.action == MotionEvent.ACTION_DOWN) {
            val list = handle.ancestors.filterIsInstance<RecyclerView>().first()
            val row = list.findContainingItemView(handle) ?: return@setOnTouchListener false
            val origin = IntArray(2)
            row.getLocationOnScreen(origin)
            val x = event.rawX - origin[0]
            val y = event.rawY - origin[1]
            val drag = RowDrag(list, position, row.height, y, row.top + y, onDragging, move)
            list.setOnDragListener(drag)
            val shadow = RowShadow(row, x, y)
            if (!handle.startDragAndDrop(null, shadow, drag, 0)) {
                list.setOnDragListener(null)
            }
        }
        true
    }
}

private class RowShadow(
    private val row: View,
    private val x: Float,
    private val y: Float
) : View.DragShadowBuilder(row) {
    private val padding = (12 * row.resources.displayMetrics.density).toInt()

    override fun onProvideShadowMetrics(size: Point, touch: Point) {
        size.set(row.width + padding * 2, row.height + padding * 2)
        touch.set(padding + x.toInt(), padding + y.toInt())
    }

    override fun onDrawShadow(canvas: Canvas) {
        val radius = padding.toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = MaterialColors.getColor(row, com.google.android.material.R.attr.colorSurfaceContainerHighest)
            setShadowLayer(radius * 0.65f, 0f, radius / 4, 0x50000000)
        }
        canvas.translate(radius, radius)
        canvas.drawRoundRect(0f, 0f, row.width.toFloat(), row.height.toFloat(), radius, radius, paint)
        row.draw(canvas)
    }
}

private class RowDrag(
    private val list: RecyclerView,
    private val source: Int,
    private val height: Int,
    private val grabY: Float,
    private val startY: Float,
    private val onDragging: (Boolean) -> Unit,
    private val move: (Int, Int?) -> Unit
) : View.OnDragListener, Runnable, RecyclerView.OnChildAttachStateChangeListener {
    private val itemAnimator = list.itemAnimator
    private val density = list.resources.displayMetrics.density
    private val placeholder = GradientDrawable().apply {
        cornerRadius = 12 * density
        setColor(MaterialColors.getColor(list, androidx.appcompat.R.attr.colorPrimary))
        alpha = 24
    }
    private var destination = source
    private var y = 0f
    private var active = true
    private var hasMoved = false

    override fun onDrag(view: View, event: DragEvent): Boolean {
        if (event.localState !== this) return false
        list.removeCallbacks(this)
        when (event.action) {
            DragEvent.ACTION_DRAG_STARTED -> {
                list.stopScroll()
                list.itemAnimator = null
                onDragging(true)
                list.overlay.add(placeholder)
                list.addOnChildAttachStateChangeListener(this)
                list.children.forEach { shift(it, false) }
                list.doOnNextLayout {
                    if (active) list.children.forEach { shift(it, false) }
                }
                list.performHapticFeedback(
                    if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.DRAG_START
                    else HapticFeedbackConstants.LONG_PRESS
                )
            }
            DragEvent.ACTION_DRAG_LOCATION -> {
                y = event.y
                run()
            }
            DragEvent.ACTION_DROP -> updateDestination(event.y)
            DragEvent.ACTION_DRAG_ENDED -> {
                active = false
                list.setOnDragListener(null)
                list.overlay.remove(placeholder)
                onDragging(false)
                if (event.result && destination != source) {
                    list.doOnNextLayout { finish() }
                    move(destination, placeholder.bounds.top - list.paddingTop)
                } else {
                    finish()
                }
            }
        }
        return true
    }

    private fun finish() {
        list.removeOnChildAttachStateChangeListener(this)
        list.children.forEach { reset(it) }
        list.itemAnimator = itemAnimator
    }

    override fun run() {
        val edge = 32 * density
        val direction = when {
            y < edge -> -1
            y > list.height - edge -> 1
            else -> 0
        }
        if (direction != 0 && list.canScrollVertically(direction)) {
            list.scrollBy(0, direction * (5 * density).toInt())
            placeholder.setBounds(0, 0, 0, 0)
            list.children.firstOrNull { it.handle()?.tag == destination }?.let { shift(it, false) }
            list.postOnAnimation(this)
        }
        updateDestination(y)
    }

    private fun updateDestination(y: Float) {
        hasMoved = hasMoved || abs(y - startY) > ViewConfiguration.get(list.context).scaledTouchSlop
        if (!hasMoved) return
        val top = y - grabY
        val row = list.children.filter { it.handle() != null }.minByOrNull {
            abs(it.insertionTop() - top)
        } ?: return
        val index = row.handle()?.tag as? Int ?: return
        if (index == destination) return
        destination = index
        list.children.forEach { shift(it, true) }
        list.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    private fun View.insertionTop(): Int {
        val index = handle()?.tag as Int
        return if (index > source) bottom - height else top
    }

    private fun shift(row: View, animate: Boolean) {
        val handle = row.handle() ?: return
        val index = handle.tag as Int
        row.alpha = if (index == source) 0f else 1f
        if (index == destination) {
            val top = row.insertionTop()
            placeholder.setBounds(row.left, top, row.right, top + height)
        }
        val offset = when (index) {
            in (source + 1)..destination -> -height
            in destination..<source -> height
            else -> 0
        }.toFloat()
        if (animate) {
            row.animate().translationY(offset).setDuration(160).start()
        } else {
            row.translationY = offset
        }
    }

    private fun reset(row: View) {
        if (row.handle() == null) return
        row.animate().cancel()
        row.translationY = 0f
        row.alpha = 1f
    }

    private fun View.handle() = findViewById<View>(R.id.drag_handle)?.takeIf { it.visibility == View.VISIBLE }

    override fun onChildViewAttachedToWindow(view: View) {
        view.doOnLayout { if (active) shift(it, false) }
    }

    override fun onChildViewDetachedFromWindow(view: View) = reset(view)
}

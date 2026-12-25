package com.kylecorry.trail_sense.main

import android.content.Context
import android.os.Build
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewTreeObserver
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import androidx.core.view.get
import androidx.core.view.size
import androidx.core.view.updatePadding
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.kylecorry.trail_sense.R
import kotlin.math.abs

class CustomBottomNavigationView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : BottomNavigationView(context, attrs) {

    /**
     * The height available to the navigation items, excluding padding. Window insets are added on
     * top of it. Set to null to restore original behavior.
     */
    var contentHeight: Int? = null
        set(value) {
            if (field != value) {
                field = value
                requestLayout()
            }
        }

    var itemLongClickListener: OnLongClickListener? = null
        set(value) {
            field = value
            bindItemLongClickListeners()
        }

    var isMenuEnabled = true
        private set

    var touchListener: ((event: MotionEvent) -> Unit)? = null

    var swipeUpListener: (() -> Unit)? = null

    private val swipeDistance = ViewConfiguration.get(context).scaledPagingTouchSlop
    private var touchStartX = 0f
    private var touchStartY = 0f
    private var touchStartTime = 0L
    private var canSwipeUp = false
    private var isSwipedUp = false

    // WHY: Below API 26, Material replaces item long-click listeners with a tooltip whenever it updates the items
    private val preDrawListener = ViewTreeObserver.OnPreDrawListener {
        bindItemLongClickListeners()
        true
    }

    init {
        val initialPaddingBottom = paddingBottom
        // WHY: Replaces Material's listener, which also insets by the IME, so the navigation stays below the keyboard
        ViewCompat.setOnApplyWindowInsetsListener(this) { view, windowInsets ->
            val systemBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.updatePadding(bottom = initialPaddingBottom + systemBars.bottom)
            windowInsets
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            viewTreeObserver.addOnPreDrawListener(preDrawListener)
        }
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(preDrawListener)
        super.onDetachedFromWindow()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        // WHY: Item views are recreated when the menu changes
        bindItemLongClickListeners()
        labelItemLongClicks()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val height = contentHeight
        if (height == null) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            return
        }
        super.onMeasure(
            widthMeasureSpec,
            MeasureSpec.makeMeasureSpec(
                height + paddingTop + paddingBottom,
                MeasureSpec.EXACTLY
            )
        )
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            touchStartX = event.x
            touchStartY = event.y
            touchStartTime = event.eventTime
            canSwipeUp = isMenuEnabled && !isInSystemGestureArea(event)
            isSwipedUp = false
        }

        if (isSwipedUp) {
            return true
        }

        if (isSwipeUp(event)) {
            isSwipedUp = true
            cancelTouch(event)
            swipeUpListener?.invoke()
            return true
        }

        touchListener?.invoke(event)
        return super.dispatchTouchEvent(event)
    }

    private fun isSwipeUp(event: MotionEvent): Boolean {
        val isHeld = event.eventTime - touchStartTime >= ViewConfiguration.getLongPressTimeout()
        val distance = touchStartY - event.y
        return canSwipeUp &&
                !isHeld &&
                event.actionMasked == MotionEvent.ACTION_MOVE &&
                distance > swipeDistance &&
                distance > abs(event.x - touchStartX)
    }

    private fun isInSystemGestureArea(event: MotionEvent): Boolean {
        val insets = ViewCompat.getRootWindowInsets(this)
            ?.getInsets(WindowInsetsCompat.Type.mandatorySystemGestures())
        return event.y >= height - (insets?.bottom ?: 0)
    }

    private fun cancelTouch(event: MotionEvent) {
        val cancel = MotionEvent.obtain(event)
        cancel.action = MotionEvent.ACTION_CANCEL
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
    }

    override fun getMaxItemCount(): Int {
        return MAX_ITEM_COUNT
    }

    private fun bindItemLongClickListeners() {
        val listener = itemLongClickListener ?: return
        for (i in 0 until menu.size) {
            findViewById<View>(menu[i].itemId)?.setOnLongClickListener(listener)
        }
    }

    private fun labelItemLongClicks() {
        for (i in 0 until menu.size) {
            val item = findViewById<View>(menu[i].itemId) ?: continue
            ViewCompat.replaceAccessibilityAction(
                item,
                AccessibilityActionCompat.ACTION_LONG_CLICK,
                context.getString(R.string.quick_actions),
                null
            )
        }
    }

    fun disable() {
        isMenuEnabled = false
        for (i in 0 until menu.size) {
            menu[i].isEnabled = false
        }
    }

    fun enable() {
        isMenuEnabled = true
        for (i in 0 until menu.size) {
            menu[i].isEnabled = true
        }
    }

    companion object {
        const val MAX_ITEM_COUNT = 8
    }

}

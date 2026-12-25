package com.kylecorry.trail_sense.shared.views

import android.content.Context
import android.os.Bundle
import android.util.AttributeSet
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.SeekBar
import com.kylecorry.andromeda.core.system.Resources

/**
 * A custom drawn view which the user can drag, and accessibility services can adjust like a slider
 */
abstract class AdjustableView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    init {
        isFocusable = true
    }

    protected abstract fun adjust(isForward: Boolean)

    override fun getAccessibilityClassName(): CharSequence {
        return SeekBar::class.java.name
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD)
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD)
    }

    override fun performAccessibilityAction(action: Int, arguments: Bundle?): Boolean {
        when (action) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> adjust(true)
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> adjust(false)
            else -> return super.performAccessibilityAction(action, arguments)
        }
        return true
    }

    protected fun dp(value: Float): Float {
        return Resources.dp(context, value)
    }
}

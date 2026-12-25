package com.kylecorry.trail_sense.tools.tools.quickactions

import android.view.MotionEvent
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.ListItemHoldQuickActionBinding
import com.kylecorry.trail_sense.shared.quickactions.QuickActionButtonView
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolQuickAction
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolQuickActionType

class HoldQuickActionView(
    private val binding: ListItemHoldQuickActionBinding,
    quickAction: ToolQuickAction
) : QuickActionButtonView {

    private var onClick: (() -> Unit)? = null
    private val hasState = quickAction.type == ToolQuickActionType.Toggle ||
            quickAction.type == ToolQuickActionType.Overlay

    var isOn = false
        private set

    var onStateChanged: ((isOn: Boolean) -> Unit)? = null

    init {
        binding.name.text = quickAction.name
        binding.state.isVisible = hasState
    }

    override var isVisible: Boolean
        get() = binding.root.isVisible
        set(value) {
            binding.root.isVisible = value
        }

    override var contentDescription: CharSequence?
        get() = binding.root.contentDescription
        set(value) {
            binding.root.contentDescription = value
        }

    override fun setIcon(icon: Int) {
        binding.icon.setImageResource(icon)
    }

    override fun setState(isOn: Boolean) {
        val isChanged = this.isOn != isOn
        this.isOn = isOn
        if (hasState) {
            val state = binding.root.context.getString(if (isOn) R.string.on else R.string.off)
            binding.state.text = state
            ViewCompat.setStateDescription(binding.root, state)
        }
        if (isChanged) {
            onStateChanged?.invoke(isOn)
        }
    }

    override fun setOnClickListener(listener: (() -> Unit)?) {
        onClick = listener
    }

    override fun setOnLongClickListener(listener: (() -> Boolean)?) = Unit

    override fun setOnTouchListener(listener: ((event: MotionEvent) -> Boolean)?) = Unit

    fun run() {
        onClick?.invoke()
    }
}

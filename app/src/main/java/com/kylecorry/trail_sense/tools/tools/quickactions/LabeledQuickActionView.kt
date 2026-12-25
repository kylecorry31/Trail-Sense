package com.kylecorry.trail_sense.tools.tools.quickactions

import androidx.core.view.isVisible
import com.kylecorry.trail_sense.databinding.ViewLabeledQuickActionBinding
import com.kylecorry.trail_sense.shared.quickactions.MaterialButtonQuickActionView
import com.kylecorry.trail_sense.shared.quickactions.QuickActionButtonView

class LabeledQuickActionView(
    private val binding: ViewLabeledQuickActionBinding,
    private val onRun: () -> Unit
) : QuickActionButtonView by MaterialButtonQuickActionView(binding.quickActionButton) {

    override var isVisible: Boolean
        get() = binding.root.isVisible
        set(value) {
            binding.root.isVisible = value
        }

    override fun setOnClickListener(listener: (() -> Unit)?) {
        binding.quickActionButton.setOnClickListener {
            onRun()
            listener?.invoke()
        }
    }
}

package com.kylecorry.trail_sense.shared.views

import android.content.Context
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.LinearLayout
import androidx.core.content.withStyledAttributes
import androidx.core.view.isVisible
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.ViewToolHeaderBinding

/**
 * The large text at the top of a tool. Its children are placed at the end, such as buttons.
 */
class ToolHeaderView(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {

    private val binding = ViewToolHeaderBinding.inflate(LayoutInflater.from(context), this)

    var status: CharSequence?
        get() = binding.toolHeaderStatus.text
        set(value) {
            binding.toolHeaderStatus.text = value
        }

    var note: CharSequence?
        get() = binding.toolHeaderNote.text
        set(value) {
            binding.toolHeaderNote.text = value
        }

    init {
        context.withStyledAttributes(attrs, R.styleable.ToolHeaderView) {
            getColorStateList(R.styleable.ToolHeaderView_android_textColor)?.let { color ->
                with(binding) { listOf(toolHeaderValue, toolHeaderPhrase, toolHeaderStatus, toolHeaderNote) }
                    .forEach { it.setTextColor(color) }
            }
        }
    }

    /**
     * Shows a measurement, such as "7.0 ft" or "2h 5min", with the units smaller than the numbers
     */
    fun showValue(text: String) {
        binding.toolHeaderValue.text = SpannableString(text).apply {
            var unitStart = 0
            for (number in NUMBER.findAll(text)) {
                shrink(unitStart, number.range.first)
                unitStart = number.range.last + 1
            }
            shrink(unitStart, text.length)
        }
        setPhraseVisible(false)
    }

    fun showPhrase(text: String) {
        binding.toolHeaderPhrase.text = text
        setPhraseVisible(true)
    }

    private fun setPhraseVisible(isVisible: Boolean) {
        binding.toolHeaderPhrase.isVisible = isVisible
        binding.toolHeaderValue.isVisible = !isVisible
    }

    private fun SpannableString.shrink(start: Int, end: Int) {
        if (end > start) {
            setSpan(RelativeSizeSpan(UNIT_SIZE), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private companion object {
        val NUMBER = Regex("[-\u2212]?\\p{Nd}+(?:[.,\u066B]\\p{Nd}+)*")
        const val UNIT_SIZE = 0.45f
    }
}

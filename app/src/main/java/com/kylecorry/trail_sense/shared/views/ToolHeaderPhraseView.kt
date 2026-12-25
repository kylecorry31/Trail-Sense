package com.kylecorry.trail_sense.shared.views

import android.content.Context
import android.text.Layout
import android.util.AttributeSet
import android.util.TypedValue
import androidx.appcompat.widget.AppCompatTextView
import java.text.BreakIterator

// WHY: The built-in auto-size needs a fixed height, but this grows when the words wrap
class ToolHeaderPhraseView(context: Context, attrs: AttributeSet?) :
    AppCompatTextView(context, attrs) {

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        for (size in MAX_TEXT_SIZE_SP downTo MIN_TEXT_SIZE_SP) {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size.toFloat())
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            if (layout == null || fits(layout)) {
                return
            }
        }
    }

    private fun fits(layout: Layout): Boolean {
        val oneLineHeight = layout.getLineBottom(0) + paddingTop + paddingBottom
        val isTruncated = layout.getEllipsisCount(layout.lineCount - 1) > 0
        return oneLineHeight <= minHeight && !isTruncated && !splitsWord(layout)
    }

    private fun splitsWord(layout: Layout): Boolean {
        val lineBreaks = BreakIterator.getLineInstance().apply { setText(layout.text.toString()) }
        return (0 until layout.lineCount - 1).any { !lineBreaks.isBoundary(layout.getLineEnd(it)) }
    }

    private companion object {
        const val MAX_TEXT_SIZE_SP = 32
        const val MIN_TEXT_SIZE_SP = 22
    }
}

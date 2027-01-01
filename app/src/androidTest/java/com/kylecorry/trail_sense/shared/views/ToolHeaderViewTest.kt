package com.kylecorry.trail_sense.shared.views

import android.content.res.Configuration
import android.graphics.Rect
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.TextView
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.test_utils.TestUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolHeaderViewTest {

    private lateinit var header: ToolHeaderView
    private val phrase: TextView
        get() = header.findViewById(R.id.tool_header_phrase)

    @Test
    fun shortPhraseKeepsTheHeightOfAValue() {
        show(NORMAL_WIDTH) { showValue("2h 0min") }
        val valueHeight = header.height

        show(NORMAL_WIDTH) { showPhrase("Dusk") }

        assertEquals(1, phrase.lineCount)
        assertEquals(valueHeight, header.height)
    }

    @Test
    fun longPhraseWrapsBeforeShrinking() {
        show(NARROW_WIDTH) { showPhrase("Dusk") }
        val oneLineHeight = header.height
        val oneLineTextSize = phrase.textSize

        show(NARROW_WIDTH, buttons = 2) { showPhrase("Emergency calls only") }

        assertEquals(2, phrase.lineCount)
        assertEquals(oneLineTextSize, phrase.textSize, sp(1f) + 0.1f)
        assertTrue(header.height > oneLineHeight)
    }

    @Test
    fun returnsToOneLineAfterALongPhrase() {
        show(NARROW_WIDTH) { showPhrase("Dusk") }
        val height = header.height
        val textSize = phrase.textSize

        show(NARROW_WIDTH, newHeader = false) { showPhrase(TOO_LONG) }
        show(NARROW_WIDTH, newHeader = false) { showPhrase("Dusk") }

        assertEquals(height, header.height)
        assertEquals(textSize, phrase.textSize, 0.1f)
    }

    @Test
    fun longPhrasesStayReadableAndClearOfTheButtons() {
        for (width in listOf(NARROW_WIDTH, NORMAL_WIDTH)) {
            for (buttons in 0..2) {
                for (text in PHRASES) {
                    show(width, buttons = buttons) { showPhrase(text) }

                    val case = "$text, $width dp, $buttons buttons"
                    val lastLine = phrase.lineCount - 1
                    assertTrue(case, phrase.lineCount <= 2)
                    assertEquals(case, 0, phrase.layout.getEllipsisCount(lastLine))
                    assertTrue(case, text[phrase.layout.getLineEnd(0) - 1] == ' ' || lastLine == 0)
                    assertReadable(case)
                    assertClearOfButtons(case)
                }
            }
        }
    }

    @Test
    fun largeFontsStayReadableAndClearOfTheButtons() {
        for (fontScale in listOf(1.3f, 2f)) {
            for (text in PHRASES) {
                show(NARROW_WIDTH, fontScale, buttons = 1) { showPhrase(text) }

                val case = "$text, font scale $fontScale"
                assertTrue(case, phrase.lineCount <= 2)
                assertReadable(case)
                assertClearOfButtons(case)
            }
        }
    }

    @Test
    fun ellipsizesAPhraseThatDoesNotFitOnTwoLines() {
        show(NARROW_WIDTH, buttons = 1) { showPhrase(TOO_LONG) }

        assertEquals(2, phrase.lineCount)
        assertTrue(phrase.layout.getEllipsisCount(1) > 0)
        assertEquals(sp(MIN_TEXT_SIZE), phrase.textSize, 0.1f)
    }

    private fun assertReadable(case: String) {
        assertTrue(case, phrase.textSize >= sp(MIN_TEXT_SIZE) - 0.1f)
        assertTrue(case, phrase.layout.height + phrase.paddingBottom <= phrase.height)
    }

    private fun assertClearOfButtons(case: String) {
        val bounds = Rect(0, 0, phrase.width, phrase.height)
        header.offsetDescendantRectToMyCoords(phrase, bounds)
        for (i in 1 until header.childCount) {
            assertTrue(case, bounds.right <= header.getChildAt(i).left)
            assertTrue(case, header.getChildAt(i).right <= header.width)
        }
    }

    private fun show(
        widthDp: Int,
        fontScale: Float = 1f,
        buttons: Int = 0,
        newHeader: Boolean = true,
        update: ToolHeaderView.() -> Unit
    ) {
        TestUtils.onMain {
            if (newHeader) {
                header = createHeader(fontScale, buttons)
            }
            header.update()
            layout(widthDp)
        }
    }

    private fun createHeader(fontScale: Float, buttons: Int): ToolHeaderView {
        val context = ContextThemeWrapper(TestUtils.context, R.style.AppTheme)
        context.applyOverrideConfiguration(
            Configuration().apply { this.fontScale = fontScale }
        )
        return ToolHeaderView(context, null).apply {
            status = "Until sunset at 4:28 PM"
            val size = Resources.dp(context, BUTTON_SIZE).toInt()
            repeat(buttons) { addView(View(context), size, size) }
        }
    }

    private fun layout(widthDp: Int) {
        val width = Resources.dp(header.context, widthDp.toFloat()).toInt()
        header.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        header.layout(0, 0, header.measuredWidth, header.measuredHeight)
    }

    private fun sp(size: Float): Float {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            size,
            header.resources.displayMetrics
        )
    }

    private companion object {
        const val NORMAL_WIDTH = 380
        const val NARROW_WIDTH = 288
        const val BUTTON_SIZE = 48f
        const val MIN_TEXT_SIZE = 22f
        const val TOO_LONG = "Emergency calls only until the phone finds another network it can use"
        val PHRASES = listOf(
            "Civil twilight",
            "Emergency calls only",
            "Nur Notrufe möglich",
            "Abkochen abgeschlossen"
        )
    }
}

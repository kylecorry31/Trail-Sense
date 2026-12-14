package com.kylecorry.trail_sense.tools.convert.ui

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.toTextFieldBuffer
import androidx.compose.ui.text.TextRange
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

internal class SignedDecimalInputTransformationTest {

    private fun applyEdit(
        initialText: String,
        initialSelection: TextRange,
        replaceStart: Int,
        replaceEnd: Int,
        inserted: String
    ): Pair<String, TextRange> {
        val state = TextFieldState(initialText = initialText, initialSelection = initialSelection)
        val buffer = state.toTextFieldBuffer()
        buffer.replace(replaceStart, replaceEnd, inserted)
        buffer.selection = TextRange(replaceStart + inserted.length)
        with(SignedDecimalInputTransformation) {
            buffer.transformInput()
        }
        return buffer.asCharSequence().toString() to buffer.selection
    }

    private fun typeSequence(
        keys: String,
        initialText: String = "",
        initialCursor: Int = initialText.length
    ): Pair<String, Int> {
        var text = initialText
        var cursor = initialCursor
        for (i in keys.indices) {
            val ch = keys[i].toString()
            val (nextText, nextSelection) = applyEdit(
                initialText = text,
                initialSelection = TextRange(cursor),
                replaceStart = cursor,
                replaceEnd = cursor,
                inserted = ch
            )
            text = nextText
            cursor = nextSelection.start
        }
        return text to cursor
    }

    @Test
    fun typingAtEndMatchesDigitsKeyListener() {
        assertEquals("15" to 2, typeSequence("1,5"))
        assertEquals("1.5" to 3, typeSequence("1..5"))
        assertEquals("15" to 2, typeSequence("1-5"))
        assertEquals("-5" to 2, typeSequence("--5"))
        assertEquals("15" to 2, typeSequence("1 5"))
        assertEquals("15" to 2, typeSequence("a15"))
        assertEquals("5" to 1, typeSequence("5-"))
        assertEquals("-" to 1, typeSequence("-"))
        assertEquals("." to 1, typeSequence("."))
        assertEquals("-." to 2, typeSequence("-."))
        assertEquals("-40" to 3, typeSequence("-40"))
    }

    @Test
    fun deleteAllClearsField() {
        val (text, selection) = applyEdit(
            initialText = "-40.5",
            initialSelection = TextRange(0, 5),
            replaceStart = 0,
            replaceEnd = 5,
            inserted = ""
        )
        assertEquals("", text)
        assertEquals(TextRange(0), selection)
    }

    @Test
    fun midNumberTypingPreservesCursorOnRejectedKeys() {
        // Type 5, tap at start, type 1, ',', 2 -> 125 (cursor at 2)
        assertEquals("125" to 2, typeSequence("1,2", initialText = "5", initialCursor = 0))

        // Type -3, tap at start, type 5 -> -3 (5 rejected, cursor stays at 0)
        assertEquals("-3" to 0, typeSequence("5", initialText = "-3", initialCursor = 0))

        // Type 1.5, tap at start, type '.' -> 1.5 (dot rejected, cursor stays at 0)
        assertEquals("1.5" to 0, typeSequence(".", initialText = "1.5", initialCursor = 0))

        // Type 15, cursor at 1, type '.' -> 1.5 (cursor at 2)
        assertEquals("1.5" to 2, typeSequence(".", initialText = "15", initialCursor = 1))

        // Type 15, cursor at 0, type '-' -> -15 (cursor at 1)
        assertEquals("-15" to 1, typeSequence("-", initialText = "15", initialCursor = 0))
    }

    @Test
    fun midNumberWholeWordComposingReplacementPreservesExistingCharactersAndCursor() {
        // Simulate IME replacing entire composing word "15" with "1,5" while cursor is at 1
        val (text1, sel1) = applyEdit(
            initialText = "15",
            initialSelection = TextRange(1),
            replaceStart = 0,
            replaceEnd = 2,
            inserted = "1,5"
        )
        assertEquals("15", text1)
        assertEquals(TextRange(1), sel1)

        // Simulate IME replacing entire composing word "-3" with "5-3" while cursor is at 0
        val (text2, sel2) = applyEdit(
            initialText = "-3",
            initialSelection = TextRange(0),
            replaceStart = 0,
            replaceEnd = 2,
            inserted = "5-3"
        )
        assertEquals("-3", text2)
        assertEquals(TextRange(0), sel2)

        // Simulate IME replacing entire composing word "1.5" with ".1.5" while cursor is at 0
        val (text3, sel3) = applyEdit(
            initialText = "1.5",
            initialSelection = TextRange(0),
            replaceStart = 0,
            replaceEnd = 3,
            inserted = ".1.5"
        )
        assertEquals("1.5", text3)
        assertEquals(TextRange(0), sel3)
    }

    @Test
    fun pasteSanitizesInvalidCharacters() {
        val (text1, sel1) = applyEdit(
            initialText = "",
            initialSelection = TextRange(0),
            replaceStart = 0,
            replaceEnd = 0,
            inserted = "1,234.5 m"
        )
        assertEquals("1234.5", text1)
        assertEquals(TextRange(6), sel1)

        val (text2, sel2) = applyEdit(
            initialText = "",
            initialSelection = TextRange(0),
            replaceStart = 0,
            replaceEnd = 0,
            inserted = "12.3.4"
        )
        assertEquals("12.34", text2)
        assertEquals(TextRange(5), sel2)

        val (text3, sel3) = applyEdit(
            initialText = "1.5",
            initialSelection = TextRange(0),
            replaceStart = 0,
            replaceEnd = 0,
            inserted = "12.3"
        )
        assertEquals("1231.5", text3)
        assertEquals(TextRange(3), sel3)

        val (text4, sel4) = applyEdit(
            initialText = "-5",
            initialSelection = TextRange(0),
            replaceStart = 0,
            replaceEnd = 0,
            inserted = "-12.3"
        )
        assertEquals("-5", text4)
        assertEquals(TextRange(0), sel4)
    }
}

package com.kylecorry.trail_sense.shared.views

import android.content.res.Configuration
import android.graphics.Rect
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.TextView
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.delay
import com.kylecorry.trail_sense.test_utils.TestUtils
import com.kylecorry.trail_sense.test_utils.TestUtils.waitFor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.util.TimeZone

class DatePickerViewTest {

    private lateinit var picker: DatePickerView
    private val today = LocalDate.now()
    private val originalTimeZone = TimeZone.getDefault()

    @Before
    fun setup() {
        TestUtils.onMain { picker = createPicker() }
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(originalTimeZone)
    }

    @Test
    fun stopsAtTheLatestDate() {
        val changes = mutableListOf<LocalDate>()
        TestUtils.onMain {
            picker.latestDate = today
            picker.setOnDateChangeListener { changes.add(it) }
        }
        assertFalse(button(R.id.next_date).isEnabled)

        TestUtils.onMain { button(R.id.prev_date).performClick() }
        assertTrue(button(R.id.next_date).isEnabled)

        TestUtils.onMain { picker.date = today.plusDays(5) }
        assertFalse(button(R.id.next_date).isEnabled)
        assertEquals(today, picker.date)
        assertEquals(listOf(today.minusDays(1), today), changes)
    }

    @Test
    fun keepsTheSelectedDateWhenTheLatestDateAdvances() {
        TestUtils.onMain {
            picker.latestDate = today.minusDays(1)
            picker.latestDate = today
        }

        assertEquals(today.minusDays(1), picker.date)
        assertTrue(button(R.id.next_date).isEnabled)
    }

    @Test
    fun holdingNextStopsAtTheLatestDate() {
        TestUtils.onMain {
            picker.latestDate = today
            picker.date = today.minusDays(3)
            button(R.id.next_date).performLongClick()
        }
        waitFor { assertEquals(today, picker.date) }

        TestUtils.onMain { button(R.id.prev_date).performClick() }
        delay(500)

        assertEquals(today.minusDays(1), picker.date)
    }

    @Test
    fun centersTheDateWhenItFits() {
        TestUtils.onMain {
            picker.searchEnabled = true
            layout(400)
        }

        assertEquals(picker.width / 2f, bounds(R.id.date_btn).exactCenterX(), 2f)
    }

    @Test
    fun keepsTheButtonsOnScreenWhenTheDateDoesNotFitInTheCenter() {
        listOf(1f, 1.5f, 2f).forEach { fontScale ->
            TestUtils.onMain {
                picker = createPicker(fontScale)
                picker.searchEnabled = true
                picker.date = LocalDate.of(2024, 9, 25)
                layout(288)
            }

            val date = button(R.id.date_btn)
            assertTrue(bounds(R.id.prev_date).right <= bounds(R.id.date_btn).left)
            assertTrue(bounds(R.id.date_btn).right <= bounds(R.id.search_btn).left)
            assertTrue(bounds(R.id.search_btn).right <= bounds(R.id.next_date).left)
            assertTrue(bounds(R.id.next_date).right <= picker.width)
            assertEquals(date.text.length, date.layout.getLineEnd(date.lineCount - 1))
            assertEquals(0, date.layout.getEllipsisCount(date.lineCount - 1))
        }
    }

    @Test
    fun updatesTheRelativeDateWhenTheDayChanges() {
        val today = TestUtils.context.getString(R.string.today)
        TimeZone.setDefault(TimeZone.getTimeZone("Etc/GMT+12"))
        val context = ContextThemeWrapper(TestUtils.context, R.style.AppTheme)
        lateinit var picker: DatePickerView
        TestUtils.onMain { picker = DatePickerView(context, null) }
        val button = picker.findViewById<TextView>(R.id.date_btn)
        val date = LocalDate.now()
        assertEquals(today, button.text.toString())

        // WHY: This zone is 26 hours ahead, so it is always a later date there
        TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"))
        TestUtils.onMain { picker.date = date }

        assertNotEquals(today, button.text.toString())
    }

    private fun createPicker(fontScale: Float = 1f): DatePickerView {
        val context = ContextThemeWrapper(TestUtils.context, R.style.AppTheme)
        context.applyOverrideConfiguration(
            Configuration().apply { this.fontScale = fontScale }
        )
        return DatePickerView(context, null)
    }

    private fun layout(widthDp: Int) {
        val width = (widthDp * picker.resources.displayMetrics.density).toInt()
        picker.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        picker.layout(0, 0, picker.measuredWidth, picker.measuredHeight)
    }

    private fun bounds(id: Int): Rect {
        val view = button(id)
        val rect = Rect(0, 0, view.width, view.height)
        picker.offsetDescendantRectToMyCoords(view, rect)
        return rect
    }

    private fun button(id: Int): TextView {
        return picker.findViewById(id)
    }
}

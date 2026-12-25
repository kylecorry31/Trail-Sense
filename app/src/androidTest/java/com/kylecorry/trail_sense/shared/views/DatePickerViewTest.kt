package com.kylecorry.trail_sense.shared.views

import android.view.ContextThemeWrapper
import android.widget.TextView
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.test_utils.TestUtils
import java.time.LocalDate
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DatePickerViewTest {

    private val originalTimeZone = TimeZone.getDefault()

    @After
    fun tearDown() {
        TimeZone.setDefault(originalTimeZone)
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
}

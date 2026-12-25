package com.kylecorry.trail_sense.shared.views

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout
import androidx.core.view.isVisible
import com.google.android.material.button.MaterialButton
import com.kylecorry.andromeda.pickers.material.AndromedaDayViewDecorator
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.CustomUiUtils
import com.kylecorry.trail_sense.shared.FormatService
import java.time.LocalDate

class DatePickerView(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {

    var date: LocalDate = LocalDate.now()
        set(value) {
            val newDate = latestDate?.takeIf { value > it } ?: value
            val changed = field != newDate
            field = newDate
            updateDateViews()
            if (changed) {
                onDateChange(newDate)
            }
        }

    var latestDate: LocalDate? = null
        set(value) {
            if (field == value) {
                return
            }
            field = value
            if (value != null && date > value) {
                date = value
            }
            updateDateViews()
        }

    var showWeekDay: Boolean = true
        set(value) {
            field = value
            updateDateViews()
        }

    var searchEnabled: Boolean = false
        set(value) {
            field = value
            search.isVisible = value
            searchBalance.isVisible = value
        }

    private val formatter = FormatService.getInstance(context)
    private val calendar: MaterialButton
    private val search: MaterialButton
    private val searchBalance: View
    private val next: MaterialButton
    private val previous: MaterialButton
    private var onDateChange: (LocalDate) -> Unit = {}
    private var onSearch: () -> Unit = {}
    private var dayViewDecorator: AndromedaDayViewDecorator? = null

    init {
        inflate(context, R.layout.view_date_picker, this)
        calendar = findViewById(R.id.date_btn)
        search = findViewById(R.id.search_btn)
        searchBalance = findViewById(R.id.search_balance)
        next = findViewById(R.id.next_date)
        previous = findViewById(R.id.prev_date)

        updateDateViews()

        calendar.setOnClickListener {
            CustomUiUtils.pickDate(context, date, dayViewDecorator, latestDate) {
                if (it != null) {
                    date = it
                }
            }
        }

        calendar.setOnLongClickListener {
            date = LocalDate.now()
            true
        }

        next.setOnClickListener {
            date = date.plusDays(1)
        }
        CustomUiUtils.setRepeatingLongPressAction(next) {
            date = date.plusDays(1)
        }

        previous.setOnClickListener {
            date = date.minusDays(1)
        }
        CustomUiUtils.setRepeatingLongPressAction(previous) {
            date = date.minusDays(1)
        }

        search.setOnClickListener {
            onSearch()
        }

    }

    fun setOnDateChangeListener(listener: (LocalDate) -> Unit) {
        onDateChange = listener
    }

    fun setOnSearchListener(listener: () -> Unit) {
        onSearch = listener
    }

    fun setDayViewDecorator(decorator: AndromedaDayViewDecorator?) {
        dayViewDecorator = decorator
    }

    fun reset() {
        date = LocalDate.now()
    }

    private fun updateDateViews() {
        calendar.text = formatter.formatRelativeDate(
            date,
            abbreviateMonth = showWeekDay,
            includeWeekDay = showWeekDay
        )
        next.isEnabled = date != latestDate
    }

}

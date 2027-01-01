package com.kylecorry.trail_sense.shared.extensions

import com.kylecorry.andromeda.core.ui.ReactiveComponent
import com.kylecorry.andromeda.fragments.useBackgroundEffect
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.trail_sense.shared.views.DatePickerView
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * @param isNow whether the time follows the current time
 */
class SelectedTime(val time: Instant, val now: Instant, val isNow: Boolean, val selector: TimeSelector) {
    val date: LocalDate = time.toZonedDateTime().toLocalDate()
}

class TimeSelector(private val onSelect: (time: Instant?) -> Unit) {

    /**
     * The time that was last selected. Dragging selects times faster than the state updates.
     */
    var latest: Instant = Instant.now()
        internal set

    /**
     * @param time the time or null to follow the current time
     */
    fun select(time: Instant?) {
        latest = time ?: Instant.now()
        onSelect(time)
    }

    /**
     * Selects the same time of day on another date
     */
    fun select(date: LocalDate) {
        val time = latest.toZonedDateTime().with(date).toInstant()
        select(time.takeUnless { isNear(it, Instant.now()) })
    }

    /**
     * Follows the current time if the selected time is close to it
     */
    fun snapToNow() {
        if (isNear(latest, Instant.now())) {
            select(null)
        }
    }

    companion object {
        private val NOW_THRESHOLD = Duration.ofMinutes(5)

        private fun isNear(time: Instant, now: Instant): Boolean {
            return Duration.between(time, now).abs() < NOW_THRESHOLD
        }
    }
}

/**
 * A time that the user can change, which is the current time until they do
 */
fun ReactiveComponent.useSelectedTime(): SelectedTime {
    val (selected, setSelected) = useState<Instant?>(null)
    val (now, setNow) = useState(Instant.now())
    useBackgroundEffect {
        while (isActive) {
            val currentTime = Instant.now()
            setNow(currentTime)
            val nextMinute = currentTime.truncatedTo(ChronoUnit.MINUTES).plus(1, ChronoUnit.MINUTES)
            delay(Duration.between(currentTime, nextMinute).toMillis())
        }
    }
    val time = selected ?: now
    val selector = useMemo {
        TimeSelector {
            setNow(Instant.now())
            setSelected(it)
        }
    }
    useEffect(selector, time) { selector.latest = time }
    return SelectedTime(time, now, selected == null, selector)
}

/**
 * Keeps the date of the date picker and the selected time the same
 */
fun ReactiveComponent.useBindDatePicker(
    datePicker: DatePickerView,
    selected: SelectedTime,
    resumed: Any?,
    onDateSelected: () -> Unit = {}
) {
    val selector = selected.selector
    useEffect(datePicker, selector, onDateSelected) {
        datePicker.setOnDateChangeListener {
            if (it != selector.latest.toZonedDateTime().toLocalDate()) {
                selector.select(it)
                onDateSelected()
            }
        }
    }
    useEffect(datePicker, selected.date, resumed) { datePicker.date = selected.date }
}

package com.kylecorry.trail_sense.shared.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import androidx.annotation.DrawableRes
import androidx.core.graphics.withTranslation
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.time.Time.duration
import com.kylecorry.sol.time.Time.hoursUntil
import com.kylecorry.sol.time.Time.toInstantRange
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.andromeda_temp.HorizontalDragListener
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class TimelineEvent(val time: Instant, @param:DrawableRes val icon: Int)

/**
 * A view with about a day of time from left to right, where the user can drag or tap to select a time
 * @param insetDp the space between the ends of the period and the edges of the view
 */
abstract class TimeRangeView(
    context: Context,
    attrs: AttributeSet?,
    insetDp: Float
) : AdjustableView(context, attrs) {

    private class HourLabel(val text: String, val x: Float, val halfWidth: Float)

    var onTimeSelected: (time: Instant) -> Unit = {}
    var onTimeSelectEnd: () -> Unit = {}

    private var period = LocalDate.now().toInstantRange()
    private var events = emptyList<TimelineEvent>()
    protected var time: Instant = period.start
        private set

    protected val inset = dp(insetDp)
    protected val textColor = Resources.androidTextColorPrimary(context)

    private val formatter = FormatService.getInstance(context)
    private val hourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = Resources.sp(context, 12f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        color = textColor
    }
    protected val hoursHeight = hourPaint.fontMetrics.let { it.descent - it.ascent } + dp(10f)

    protected val eventIconSize = dp(14f)
    private val eventIcons = mutableMapOf<Int, Drawable?>()

    init {
        contentDescription = context.getString(R.string.time)
        setOnTouchListener(
            HorizontalDragListener(
                this,
                onTap = { selectTime(getTime(it.x)) },
                onDragEnd = { onTimeSelectEnd() },
                onDrag = { position, _ -> selectTime(getTime(position.x)) }
            )
        )
    }

    protected fun show(period: Range<Instant>, time: Instant, events: List<TimelineEvent>) {
        this.period = period
        this.time = time
        this.events = events.filter { it.time in period }
        invalidate()
    }

    /**
     * Draws the hours at the bottom of the view
     */
    protected fun drawHours(canvas: Canvas) {
        val y = height - hoursHeight / 2 - (hourPaint.ascent() + hourPaint.descent()) / 2
        val labels = HOUR_INTERVALS.map(::getHourLabels).firstOrNull(::isRoomFor) ?: return
        for (label in labels) {
            canvas.drawText(label.text, label.x, y, hourPaint)
        }
    }

    private fun getHourLabels(interval: Int): List<HourLabel> {
        val firstHour = period.start.toZonedDateTime().truncatedTo(ChronoUnit.HOURS)
        return generateSequence(firstHour) { it.plusHours(1) }
            .takeWhile { it.toInstant() <= period.end }
            .filter { it.hour % interval == 0 && it.toInstant() in period }
            .map {
                val text = formatter.formatTime(it, includeSeconds = false, includeMinutes = false)
                val halfWidth = hourPaint.measureText(text) / 2
                val x = getX(it.toInstant()).coerceIn(halfWidth, maxOf(halfWidth, width - halfWidth))
                HourLabel(text, x, halfWidth)
            }
            .toList()
    }

    private fun isRoomFor(labels: List<HourLabel>): Boolean {
        return labels.zipWithNext().all { (a, b) -> b.x - a.x >= a.halfWidth + b.halfWidth + dp(3f) }
    }

    /**
     * @param hiddenX the pixel that events are hidden near
     */
    protected fun drawEvents(canvas: Canvas, top: Float, hiddenX: Float? = null) {
        val size = eventIconSize.toInt()
        for (event in events) {
            val x = getX(event.time)
            if (hiddenX != null && x in (hiddenX - dp(9f))..(hiddenX + dp(9f))) {
                continue
            }
            val icon = eventIcons.getOrPut(event.icon) {
                Resources.drawable(context, event.icon)?.mutate()?.apply {
                    setTint(textColor)
                    setBounds(0, 0, size, size)
                }
            }
            val left = (x - eventIconSize / 2).coerceIn(0f, width - eventIconSize)
            canvas.withTranslation(left, top) { icon?.draw(this) }
        }
    }

    protected fun getX(time: Instant): Float {
        return inset + period.start.hoursUntil(time) / period.start.hoursUntil(period.end) * (width - 2 * inset)
    }

    protected fun getTime(x: Float): Instant {
        val percent = (x.toDouble() - inset) / (width - 2 * inset)
        return period.start.plusMillis((percent * period.duration().toMillis()).toLong())
    }

    private fun selectTime(time: Instant) {
        // WHY: The end is the start of the next day, which would change the day being shown
        val last = period.end.minus(Duration.ofMinutes(1))
        onTimeSelected(time.coerceIn(period.start, last))
    }

    override fun adjust(isForward: Boolean) {
        selectTime(if (isForward) time.plus(ACCESSIBILITY_STEP) else time.minus(ACCESSIBILITY_STEP))
    }

    private companion object {
        val HOUR_INTERVALS = listOf(3, 6, 12)
        val ACCESSIBILITY_STEP: Duration = Duration.ofMinutes(15)
    }
}

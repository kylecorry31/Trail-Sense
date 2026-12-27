package com.kylecorry.trail_sense.shared.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.core.graphics.withTranslation
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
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
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

class TimelineEvent(val time: Instant, @param:DrawableRes val icon: Int)

/**
 * A slider for the time of day, with a bar for each thing that happens during parts of the day
 */
class TimelineView(context: Context, attrs: AttributeSet?) : AdjustableView(context, attrs) {

    /**
     * @param icon what is shown before the bar, or null if none of the bars have an icon
     */
    class Bar(@param:ColorInt val color: Int, val periods: List<Range<Instant>>, val icon: Drawable? = null)

    private class HourLabel(val text: String, val x: Float, val halfWidth: Float)

    var onTimeSelected: (time: Instant) -> Unit = {}
    var onTimeSelectEnd: () -> Unit = {}

    /**
     * Whether the time is a handle, or a line for when it can't be dragged
     */
    var hasHandle = true

    private var period = LocalDate.now().toInstantRange()
    private var time = period.start
    private var bars = emptyList<Bar>()
    private var events = emptyList<TimelineEvent>()

    private val formatter = FormatService.getInstance(context)
    private val textColor = Resources.androidTextColorPrimary(context)
    private val hourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = Resources.sp(context, 12f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        color = textColor
    }
    private val hoursHeight = hourPaint.fontMetrics.let { it.descent - it.ascent } + dp(10f)

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trackColor = textColor.withAlpha(30)
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textColor }

    private val hasIcons
        get() = bars.any { it.icon != null }
    private val iconSize = dp(20f)
    private val inset = dp(20f)
    private val startInset
        get() = if (hasIcons) inset + iconSize else inset
    private val barHeight
        get() = dp(if (hasIcons) 8f else 4f)
    private val barSpacing
        get() = if (hasIcons) iconSize + dp(6f) else barHeight + dp(3f)
    private val handleWidth
        get() = dp(if (hasHandle) 4f else 2f)
    private val handleHeight
        get() = if (hasHandle) dp(24f) else barsBottom - barsTop + dp(12f)
    private val handleGap
        get() = handleWidth / 2 + dp(3f)

    private val eventIconSize = dp(14f)
    private val eventIcons = mutableMapOf<Int, Drawable?>()
    private val eventTop = dp(6f)
    private val barsTop
        get() = if (hasHandle || events.isNotEmpty()) dp(27f) else dp(12f)
    private val barsBottom
        get() = barsTop + (bars.size - 1) * barSpacing + barHeight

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

    fun show(period: Range<Instant>, time: Instant, bars: List<Bar>, events: List<TimelineEvent>) {
        if (bars.size != this.bars.size) {
            requestLayout()
        }
        this.period = period
        this.time = time
        this.bars = bars
        this.events = events.filter { it.time in period }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            getDefaultSize(suggestedMinimumWidth, widthMeasureSpec),
            resolveSize(ceil(barsBottom + dp(4f) + hoursHeight).toInt(), heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val x = getX(time)
        bars.forEachIndexed { index, bar -> drawBar(canvas, bar, barsTop + index * barSpacing, x) }
        drawEvents(canvas, x)
        drawHours(canvas)
        drawHandle(canvas, x)
    }

    private fun drawHandle(canvas: Canvas, x: Float) {
        val radius = handleWidth / 2
        val top = (barsTop + barsBottom - handleHeight) / 2
        canvas.drawRoundRect(x - radius, top, x + radius, top + handleHeight, radius, radius, handlePaint)
    }

    private fun drawBar(canvas: Canvas, bar: Bar, top: Float, handleX: Float) {
        bar.icon?.let {
            it.setBounds(0, 0, iconSize.toInt(), iconSize.toInt())
            canvas.withTranslation(dp(4f), top + (barHeight - iconSize) / 2) { it.draw(this) }
        }
        drawPeriod(canvas, startInset, width - inset, top, trackColor, handleX)
        for (period in bar.periods) {
            val left = getX(period.start).coerceAtLeast(startInset)
            val right = getX(period.end).coerceAtMost(width - inset)
            drawPeriod(canvas, left, right, top, bar.color, handleX)
        }
    }

    private fun drawPeriod(canvas: Canvas, left: Float, right: Float, top: Float, color: Int, handleX: Float) {
        barPaint.color = color
        if (hasHandle) {
            drawSegment(canvas, left, min(right, handleX - handleGap), top)
            drawSegment(canvas, max(left, handleX + handleGap), right, top)
        } else {
            drawSegment(canvas, left, right, top)
        }
    }

    private fun drawSegment(canvas: Canvas, left: Float, right: Float, top: Float) {
        if (right > left) {
            canvas.drawRoundRect(left, top, right, top + barHeight, barHeight / 2, barHeight / 2, barPaint)
        }
    }

    private fun drawHours(canvas: Canvas) {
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

    private fun drawEvents(canvas: Canvas, handleX: Float) {
        val size = eventIconSize.toInt()
        for (event in events) {
            val x = getX(event.time)
            if (x in (handleX - dp(9f))..(handleX + dp(9f))) {
                continue
            }
            val icon = eventIcons.getOrPut(event.icon) {
                Resources.drawable(context, event.icon)?.mutate()?.apply {
                    setTint(textColor)
                    setBounds(0, 0, size, size)
                }
            }
            val left = (x - eventIconSize / 2).coerceIn(0f, width - eventIconSize)
            canvas.withTranslation(left, eventTop) { icon?.draw(this) }
        }
    }

    private fun getX(time: Instant): Float {
        return startInset + period.start.hoursUntil(time) / period.start.hoursUntil(period.end) * (width - startInset - inset)
    }

    private fun getTime(x: Float): Instant {
        val percent = (x.toDouble() - startInset) / (width - startInset - inset)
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

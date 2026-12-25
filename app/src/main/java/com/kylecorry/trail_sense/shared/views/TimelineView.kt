package com.kylecorry.trail_sense.shared.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import androidx.annotation.ColorInt
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.sol.math.Range
import java.time.Instant
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * A slider for the time of day, with a bar for each thing that happens during parts of the day
 */
class TimelineView(context: Context, attrs: AttributeSet?) : TimeRangeView(context, attrs, INSET_DP) {

    class Bar(@param:ColorInt val color: Int, val periods: List<Range<Instant>>)

    private var bars = emptyList<Bar>()

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trackColor = textColor.withAlpha(30)
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textColor }

    private val barHeight = dp(4f)
    private val barSpacing = barHeight + dp(3f)
    private val handleWidth = dp(4f)
    private val handleHeight = dp(24f)
    private val handleGap = handleWidth / 2 + dp(3f)
    private val eventTop = dp(6f)
    private val barsTop = dp(27f)
    private val barsBottom: Float
        get() = barsTop + (bars.size - 1) * barSpacing + barHeight

    fun show(period: Range<Instant>, time: Instant, bars: List<Bar>, events: List<TimelineEvent>) {
        if (bars.size != this.bars.size) {
            requestLayout()
        }
        this.bars = bars
        show(period, time, events)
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
        drawEvents(canvas, eventTop, hiddenX = x)
        drawHours(canvas)
        drawHandle(canvas, x)
    }

    private fun drawHandle(canvas: Canvas, x: Float) {
        val radius = handleWidth / 2
        val top = (barsTop + barsBottom - handleHeight) / 2
        canvas.drawRoundRect(x - radius, top, x + radius, top + handleHeight, radius, radius, handlePaint)
    }

    private fun drawBar(canvas: Canvas, bar: Bar, top: Float, handleX: Float) {
        drawPeriod(canvas, inset, width - inset, top, trackColor, handleX)
        for (period in bar.periods) {
            val left = getX(period.start).coerceAtLeast(inset)
            val right = getX(period.end).coerceAtMost(width - inset)
            drawPeriod(canvas, left, right, top, bar.color, handleX)
        }
    }

    private fun drawPeriod(canvas: Canvas, left: Float, right: Float, top: Float, color: Int, handleX: Float) {
        barPaint.color = color
        drawSegment(canvas, left, min(right, handleX - handleGap), top)
        drawSegment(canvas, max(left, handleX + handleGap), right, top)
    }

    private fun drawSegment(canvas: Canvas, left: Float, right: Float, top: Float) {
        if (right > left) {
            canvas.drawRoundRect(left, top, right, top + barHeight, barHeight / 2, barHeight / 2, barPaint)
        }
    }

    companion object {
        const val INSET_DP = 20f
    }
}

package com.kylecorry.trail_sense.tools.tides.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import androidx.appcompat.content.res.AppCompatResources
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.sol.math.interpolation.Interpolation
import com.kylecorry.sol.time.Time.hoursUntil
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.views.AdjustableView
import com.kylecorry.trail_sense.shared.views.chart.ChartStyle
import com.kylecorry.trail_sense.tools.tides.domain.DaylightPeriod
import com.kylecorry.trail_sense.tools.tides.domain.TideListEntry
import com.kylecorry.trail_sense.tools.tides.domain.TideTimeline
import java.time.Duration
import java.time.Instant
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Shows a day of tides with the selected time fixed at the center, above a line of the days and nights
 *
 * @param maxTextScale the most that the font scale can enlarge the labels
 */
class TideCurveView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet?,
    private val maxTextScale: Float = Float.MAX_VALUE
) : AdjustableView(context, attrs) {

    /**
     * Called when an accessibility service moves the time
     */
    var onTimeStep: (step: Duration) -> Unit = {}

    var showDaylight = true
        set(value) {
            field = value
            requestLayout()
        }

    private val formatter = FormatService.getInstance(context)
    private val tideFormatter = TideFormatService(context)

    private var timeline: TideTimeline? = null
    private var time = Instant.EPOCH
    private val curve = Path()

    private val textColor = Resources.androidTextColorPrimary(context)

    private val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(ChartStyle.LINE_THICKNESS_DP)
        strokeJoin = Paint.Join.ROUND
        color = textColor
    }
    private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = dp(1f)
        color = textColor.withAlpha(110)
    }
    private val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textColor }
    private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = getTextSize(15f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        color = textColor
    }
    private val heightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = getTextSize(13f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        color = textColor.withAlpha(191)
    }
    private val daylightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(2f)
    }

    private val dayColor = context.getColor(R.color.tide_daylight)
    private val dayIcon = getIcon(R.drawable.ic_daytime, dayColor)
    private val nightColor = textColor.withAlpha(153)
    private val nightIcon = getIcon(R.drawable.ic_nighttime, nightColor)

    private val curveGap = dp(10f)
    private val timeLineHeight = timePaint.fontMetrics.let { it.descent - it.ascent }
    private val labelHeight = timeLineHeight + heightPaint.fontMetrics.let { it.descent - it.ascent }
    private val curveTop = labelHeight + curveGap
    private val spaceBelowCurve: Float
        get() = curveGap + labelHeight + if (showDaylight) dp(32f) else 0f
    private val curveBottom: Float
        get() = height - spaceBelowCurve
    private val daylightY: Float
        get() = height - dp(16f)

    init {
        contentDescription = context.getString(R.string.time)
    }

    /**
     * @param timeline must cover half a day on both sides of the time
     */
    fun showTides(timeline: TideTimeline, time: Instant) {
        this.timeline = timeline
        this.time = time
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredHeight = ceil(curveTop + dp(CURVE_HEIGHT_DP) + spaceBelowCurve).toInt()
        setMeasuredDimension(
            getDefaultSize(suggestedMinimumWidth, widthMeasureSpec),
            resolveSize(desiredHeight, heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val timeline = timeline ?: return
        if (showDaylight) {
            drawDaylight(canvas, timeline.daylight)
        }
        drawCurve(canvas, timeline)

        val centerY = getY(timeline, timeline.getWaterLevel(time))
        val (high, low) = timeline.tides.partition { it.tide.isHigh }
        val isCenterLabeled = drawLabels(canvas, timeline, high)
        drawLabels(canvas, timeline, low)

        val center = width / 2f
        if (!isCenterLabeled) {
            canvas.drawLine(center, 0f, center, centerY, markerPaint)
        }
        canvas.drawCircle(center, centerY, dp(6f), pointPaint)
    }

    private fun drawCurve(canvas: Canvas, timeline: TideTimeline) {
        curve.rewind()
        for (level in timeline.waterLevels) {
            val x = getX(level.time)
            if (x < -width / 8f || x > width * 1.125f) {
                continue
            }
            val y = getY(timeline, level.value)
            if (curve.isEmpty) curve.moveTo(x, y) else curve.lineTo(x, y)
        }
        canvas.drawPath(curve, curvePaint)
    }

    /**
     * @return true if one of the labels is on the center line
     */
    private fun drawLabels(canvas: Canvas, timeline: TideTimeline, tides: List<TideListEntry>): Boolean {
        val spacing = dp(6f)
        var lastRight = Float.NEGATIVE_INFINITY
        var isCenterLabeled = false
        val visibleTides = tides.map { it.tide }.filter { getX(it.time.toInstant()) in 0f..width.toFloat() }
        for (tide in visibleTides) {
            val timeText = formatter.formatTime(tide.time.toInstant(), includeSeconds = false)
            val heightText = tide.height?.let(tideFormatter::formatShortHeight)
            val textWidth = maxOf(timePaint.measureText(timeText), heightText?.let(heightPaint::measureText) ?: 0f)
            val edge = spacing + textWidth / 2
            val x = getX(tide.time.toInstant()).coerceAtMost(width - edge).coerceAtLeast(edge)
            val left = x - textWidth / 2
            val right = x + textWidth / 2
            if (left < lastRight + spacing) {
                continue
            }
            lastRight = right

            val y = getY(timeline, timeline.getWaterLevel(tide.time.toInstant()))
            val textHeight = if (heightText == null) timeLineHeight else labelHeight
            val top = if (tide.isHigh) y - curveGap - textHeight else y + curveGap
            canvas.drawText(timeText, x, top - timePaint.fontMetrics.ascent, timePaint)
            heightText?.let {
                canvas.drawText(it, x, top + timeLineHeight - heightPaint.fontMetrics.ascent, heightPaint)
            }
            isCenterLabeled = isCenterLabeled || width / 2f in (left - spacing)..(right + spacing)
        }
        return isCenterLabeled
    }

    private fun drawDaylight(canvas: Canvas, periods: List<DaylightPeriod>) {
        val gap = dp(4f)
        for (period in periods) {
            val left = getX(period.start) + gap
            val right = getX(period.end) - gap
            val isVisible = right >= 0 && left <= width && right > left
            if (isVisible) {
                drawDaylightPeriod(canvas, period.isDay, left, right)
            }
        }
    }

    private fun drawDaylightPeriod(canvas: Canvas, isDay: Boolean, left: Float, right: Float) {
        val iconRadius = dp(9f)
        val iconSpace = iconRadius + dp(5f)
        daylightPaint.color = if (isDay) dayColor else nightColor
        if (right - left < 2 * iconSpace + dp(4f)) {
            canvas.drawLine(left, daylightY, right, daylightY, daylightPaint)
            return
        }

        // WHY: A bar that fills the view is polar day or night, which can have its middle weeks away
        val center = if (left <= 0 && right >= width) width / 2f else (left + right) / 2
        canvas.drawLine(left, daylightY, center - iconSpace, daylightY, daylightPaint)
        canvas.drawLine(center + iconSpace, daylightY, right, daylightY, daylightPaint)
        val icon = if (isDay) dayIcon else nightIcon
        icon.setBounds(
            (center - iconRadius).roundToInt(),
            (daylightY - iconRadius).roundToInt(),
            (center + iconRadius).roundToInt(),
            (daylightY + iconRadius).roundToInt()
        )
        icon.draw(canvas)
    }

    private fun getX(time: Instant): Float {
        return width / 2f + this.time.hoursUntil(time) * width / VISIBLE_HOURS
    }

    private fun getY(timeline: TideTimeline, level: Float): Float {
        val range = timeline.waterLevelRange
        return Interpolation.map(level, range.start, range.end, curveBottom, curveTop)
    }

    override fun adjust(isForward: Boolean) {
        onTimeStep(if (isForward) ACCESSIBILITY_STEP else ACCESSIBILITY_STEP.negated())
    }

    private fun getTextSize(size: Float): Float {
        return min(Resources.sp(context, size), dp(size) * maxTextScale)
    }

    private fun getIcon(id: Int, color: Int): Drawable {
        return AppCompatResources.getDrawable(context, id)!!.mutate().apply { setTint(color) }
    }

    companion object {
        const val VISIBLE_HOURS = 24
        private const val CURVE_HEIGHT_DP = 48f
        private val ACCESSIBILITY_STEP = Duration.ofHours(1)
    }
}

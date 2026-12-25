package com.kylecorry.trail_sense.tools.tides.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.provider.Settings
import android.util.AttributeSet
import android.view.View
import com.kylecorry.andromeda.core.math.DecimalFormatter
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.math.interpolation.Interpolation
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.views.chart.RoundedChartRange
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Fills the view with water up to the tide's level
 */
class TideWaterView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    private class Water(val level: Float, val range: Range<Float>, val showScale: Boolean)

    private val prefs = UserPreferences(context)
    private val units = prefs.baseDistanceUnits
    private var water: Water? = null
    private var scaleTop = 0f
    private var scaleBottom = 0f
    private val waves = WaveMotion()
    private var lastFrameTime = 0L

    private val topColor = context.getColor(R.color.tide_water_top)
    private val middleColor = context.getColor(R.color.tide_water_middle)
    private val bottomColor = context.getColor(R.color.tide_water_bottom)

    private val waterPaint = Paint()
    private val surfacePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
        color = context.getColor(R.color.tide_water_surface)
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = dp(1.6f)
        color = Resources.androidTextColorPrimary(context)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = Resources.sp(context, 15f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        color = Resources.androidTextColorPrimary(context)
    }

    private val surface = Path()
    private val crest = Path()
    private var gradientTop = Float.NaN

    /**
     * @param level the water level in meters
     * @param range the lowest and highest water levels in meters
     * @param showScale false when the water level isn't a real height
     */
    fun showWater(level: Float, range: Range<Float>, showScale: Boolean) {
        water = Water(level, range, showScale)
        invalidate()
    }

    /**
     * Moves the waves for a moment, unless animations or power saving mode prevent it
     */
    fun makeWaves() {
        if (!waves.isMoving) {
            if (!areAnimationsEnabled()) {
                return
            }
            lastFrameTime = SystemClock.uptimeMillis()
        }
        waves.start()
        invalidate()
    }

    fun clear() {
        water = null
        invalidate()
    }

    /**
     * Sets where the lowest and highest water levels are, in pixels from the top of the view
     */
    fun setScaleBounds(top: Float, bottom: Float) {
        scaleTop = top
        scaleBottom = bottom
        invalidate()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (!isVisible) {
            waves.stop()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        gradientTop = Float.NaN
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val water = water ?: return
        advanceWaves()
        val margin = getScaleMargin()
        val y = Interpolation.map(
            water.level,
            water.range.start,
            water.range.end,
            scaleBottom - margin,
            scaleTop + margin
        )
        drawWater(canvas, y)
        if (water.showScale) {
            drawScale(canvas, water.range)
        }
        if (waves.isMoving) {
            postInvalidateOnAnimation()
        }
    }

    private fun advanceWaves() {
        if (!waves.isMoving) {
            return
        }
        val time = SystemClock.uptimeMillis()
        waves.advance((time - lastFrameTime).coerceAtMost(MAX_FRAME_MILLIS))
        lastFrameTime = time
    }

    private fun drawWater(canvas: Canvas, y: Float) {
        if (y != gradientTop) {
            gradientTop = y
            waterPaint.shader = LinearGradient(
                0f, y, 0f, height.toFloat(),
                intArrayOf(topColor, middleColor, bottomColor),
                floatArrayOf(0f, 0.75f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        val seconds = waves.position
        val density = dp(1f)
        val step = dp(WAVE_STEP_DP)
        surface.rewind()
        var x = -step
        while (x <= width + step) {
            val waveX = (x - width / 2f) / density
            val wave = 3.2 * sin(waveX * 0.021 + seconds) + 1.8 * sin(waveX * 0.047 - seconds * 1.33)
            val waveY = y + dp(wave.toFloat()) * waves.height
            if (surface.isEmpty) surface.moveTo(x, waveY) else surface.lineTo(x, waveY)
            x += step
        }

        // WHY: Filling a path the size of the screen is slow, so only the wave itself is a path
        val crestBottom = ceil(y + dp(WAVE_HEIGHT_DP))
        crest.set(surface)
        crest.lineTo(x, crestBottom)
        crest.lineTo(-step, crestBottom)
        crest.close()
        canvas.drawPath(crest, waterPaint)
        canvas.drawRect(0f, crestBottom, width.toFloat(), height.toFloat(), waterPaint)
        canvas.drawPath(surface, surfacePaint)
    }

    private fun drawScale(canvas: Canvas, range: Range<Float>) {
        val margin = getScaleMargin()
        val lowest = Distance.meters(range.start).convertTo(units).value
        val highest = Distance.meters(range.end).convertTo(units).value
        val pixelsPerUnit = (scaleBottom - scaleTop - 2 * margin) / (highest - lowest)
        if (pixelsPerUnit <= 0f || !pixelsPerUnit.isFinite()) {
            return
        }

        val step = RoundedChartRange.getLabelSpacing(labelPaint.textSize * LABEL_SPACING / pixelsPerUnit)
        val decimalPlaces = if (step >= 1f) 0 else if (step >= 0.1f) 1 else 2
        val isMirrored = layoutDirection == LAYOUT_DIRECTION_RTL
        val edge = if (isMirrored) 0f else width.toFloat()
        val inward = if (isMirrored) 1 else -1
        labelPaint.textAlign = if (isMirrored) Paint.Align.LEFT else Paint.Align.RIGHT

        val start = lowest - margin / pixelsPerUnit
        val end = highest + margin / pixelsPerUnit
        Interpolation.getMultiplesBetween(start, end, step / 2).forEach { value ->
            val y = scaleBottom - margin - (value - lowest) * pixelsPerUnit
            val isLabeled = isMultipleOf(value, step)
            val tickLength = dp(if (isLabeled) 18f else 9f)
            canvas.drawLine(edge, y, edge + inward * tickLength, y, tickPaint)
            if (isLabeled) {
                val text = DecimalFormatter.format(value + 0f, decimalPlaces)
                val baseline = y - (labelPaint.ascent() + labelPaint.descent()) / 2
                canvas.drawText(text, edge + inward * dp(24f), baseline, labelPaint)
            }
        }
    }

    private fun isMultipleOf(value: Float, step: Float): Boolean {
        val multiple = (value / step).roundToInt()
        return abs(value - multiple * step) < step / 4
    }

    private fun getScaleMargin(): Float {
        return labelPaint.textSize / 2 + dp(2f)
    }

    private fun areAnimationsEnabled(): Boolean {
        val scale = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        return scale > 0f && !prefs.isLowPowerModeOn
    }

    private fun dp(value: Float): Float {
        return Resources.dp(context, value)
    }

    private companion object {
        const val MAX_FRAME_MILLIS = 100L
        const val WAVE_HEIGHT_DP = 5f
        const val WAVE_STEP_DP = 4f
        const val LABEL_SPACING = 2.4f
    }
}

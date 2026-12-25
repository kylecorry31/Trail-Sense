package com.kylecorry.trail_sense.tools.astronomy.ui.sky

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.annotation.ColorInt
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.trail_sense.R
import kotlin.math.roundToInt

class SkyPainter(private val context: Context) {

    var showAtmosphere = true

    private val skyPaint = Paint()
    private val groundPaint = Paint().apply { color = SkyColors.NIGHT }
    private val scalePaint = Paint().apply {
        color = Resources.getAndroidColorAttr(context, android.R.attr.colorBackground)
    }
    private val horizonPaint = Paint().apply {
        strokeWidth = dp(1f)
        color = Color.WHITE.withAlpha(150)
    }
    private val twilightPaint = Paint().apply { strokeWidth = dp(1f) }
    private val pathPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val moonPathEffect = DashPathEffect(floatArrayOf(dp(1f), dp(6f)), 0f)
    private val glowPaint = Paint()
    private val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sunColor = context.getColor(R.color.sun)
    private val lowMoonFilter = PorterDuffColorFilter(LOW_MOON_TINT, PorterDuff.Mode.MULTIPLY)
    private val imagePaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val imageBounds = RectF()
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val twilightNames = listOf(
        context.getString(R.string.sun_civil),
        context.getString(R.string.sun_nautical),
        context.getString(R.string.sun_astronomical)
    )
    private val twilightNamePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = Resources.sp(context, 14f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    val labelHeight = labelPaint.fontMetrics.let { it.descent - it.ascent }

    /**
     * @param headerBottom the sky keeps one color down to here, so the text on top of it is readable
     */
    fun drawSky(canvas: Canvas, sunAltitude: Float, headerBottom: Float, horizon: Float) {
        skyPaint.shader = LinearGradient(
            0f,
            getGradientTop(headerBottom, horizon),
            0f,
            horizon,
            getTopColor(sunAltitude),
            getHorizonColor(sunAltitude),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, canvas.width.toFloat(), horizon, skyPaint)
    }

    private fun getTopColor(sunAltitude: Float): Int {
        return if (showAtmosphere) SkyColors.getTopColor(sunAltitude) else SkyColors.DAY
    }

    private fun getHorizonColor(sunAltitude: Float): Int {
        return if (showAtmosphere) SkyColors.getHorizonColor(sunAltitude) else SkyColors.DAY
    }

    private fun getGradientTop(headerBottom: Float, horizon: Float): Float {
        return maxOf(horizon * 0.42f, headerBottom).coerceAtMost(horizon - 1)
    }

    /**
     * @param bottom where the scale below the ground starts
     */
    fun drawGround(canvas: Canvas, horizon: Float, bottom: Float) {
        val width = canvas.width.toFloat()
        canvas.drawRect(0f, horizon, width, bottom, groundPaint)
        canvas.drawRect(0f, bottom, width, canvas.height.toFloat(), scalePaint)
    }

    fun drawHorizon(canvas: Canvas, horizon: Float) {
        canvas.drawLine(0f, horizon, canvas.width.toFloat(), horizon, horizonPaint)
    }

    fun drawTwilightLines(canvas: Canvas, horizon: Float, pixelsPerDegree: Float) {
        val bandHeight = DEGREES_PER_BAND * pixelsPerDegree
        twilightPaint.color = Color.WHITE.withAlpha(getAlpha(0.25f))
        for (band in 1..twilightNames.size) {
            val y = horizon + band * bandHeight
            canvas.drawLine(0f, y, canvas.width.toFloat(), y, twilightPaint)
        }
    }

    /**
     * @param sunX the pixel of the sun, since the names are on the other side of the view
     */
    fun drawTwilightNames(
        canvas: Canvas,
        sunAltitude: Float,
        sunX: Float,
        horizon: Float,
        pixelsPerDegree: Float
    ) {
        val visibility = ((3 - sunAltitude) / 4).coerceIn(0f, 1f) * ((24 + sunAltitude) / 4).coerceIn(0f, 1f)
        if (visibility == 0f) {
            return
        }
        val bandHeight = DEGREES_PER_BAND * pixelsPerDegree
        // WHY: Names that are taller than the bands would cover each other
        twilightNamePaint.textSize = minOf(Resources.sp(context, 12f), bandHeight * 0.85f)
        val isOnLeft = sunX > canvas.width / 2f
        twilightNamePaint.textAlign = if (isOnLeft) Paint.Align.LEFT else Paint.Align.RIGHT
        val x = if (isOnLeft) dp(14f) else canvas.width - dp(14f)
        twilightNames.forEachIndexed { index, name ->
            val isCurrent = !isSunUp(sunAltitude) && (-sunAltitude / DEGREES_PER_BAND).toInt() == index
            twilightNamePaint.typeface = if (isCurrent) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            twilightNamePaint.color = Color.WHITE.withAlpha(getAlpha(visibility * (if (isCurrent) 1f else 0.6f)))
            drawTextWithHalo(canvas, name, x, horizon + (index + 0.5f) * bandHeight, twilightNamePaint, SkyColors.NIGHT)
        }
    }

    /**
     * @param y the vertical center of the text
     */
    fun drawTextWithHalo(canvas: Canvas, text: String, x: Float, y: Float, paint: Paint, haloColor: Int) {
        val baseline = y - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2
        haloPaint.set(paint)
        haloPaint.color = haloColor.withAlpha(Color.alpha(paint.color) * HALO_ALPHA / 255)
        haloPaint.style = Paint.Style.STROKE
        haloPaint.strokeWidth = dp(3f)
        haloPaint.strokeJoin = Paint.Join.ROUND
        canvas.drawText(text, x, baseline, haloPaint)
        canvas.drawText(text, x, baseline, paint)
    }

    /**
     * @param x the center of the sun or moon that the label is next to
     */
    fun drawLabelBeside(canvas: Canvas, text: String, x: Float, y: Float, bodyRadius: Float, @ColorInt haloColor: Int) {
        val offset = bodyRadius + dp(7f)
        val isOnRight = x + offset + labelPaint.measureText(text) < canvas.width - dp(8f)
        labelPaint.textAlign = if (isOnRight) Paint.Align.LEFT else Paint.Align.RIGHT
        drawTextWithHalo(canvas, text, if (isOnRight) x + offset else x - offset, y, labelPaint, haloColor)
        labelPaint.textAlign = Paint.Align.CENTER
    }

    fun drawPaths(canvas: Canvas, sunPath: Path, moonPath: Path, isBelowHorizon: Boolean) {
        pathPaint.strokeWidth = dp(1.5f)
        pathPaint.pathEffect = moonPathEffect
        pathPaint.color = Color.WHITE.withAlpha(getAlpha(if (isBelowHorizon) 0.5f else 0.6f))
        canvas.drawPath(moonPath, pathPaint)

        pathPaint.strokeWidth = dp(2f)
        pathPaint.pathEffect = null
        pathPaint.color = if (isBelowHorizon) LOW_SUN_PATH_COLOR else SUN_PATH_COLOR
        canvas.drawPath(sunPath, pathPaint)
    }

    /**
     * @param eclipse the image of the sun during an eclipse, or null if there isn't one
     */
    fun drawSun(canvas: Canvas, x: Float, y: Float, radius: Float, sunAltitude: Float, eclipse: Bitmap?) {
        val glowRadius = dp(GLOW_RADIUS_DP)
        glowPaint.shader = RadialGradient(
            x,
            y,
            glowRadius,
            SUN_GLOW_COLOR.withAlpha(getGlowAlpha(sunAltitude)),
            SUN_GLOW_COLOR.withAlpha(0),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(x, y, glowRadius, glowPaint)
        if (eclipse != null) {
            drawImage(canvas, x, y, radius, eclipse)
        } else {
            sunPaint.color = sunColor
            canvas.drawCircle(x, y, radius, sunPaint)
        }
    }

    fun drawLowSun(canvas: Canvas, x: Float, y: Float, radius: Float, opacity: Float = 1f) {
        sunPaint.color = LOW_SUN_COLOR.withAlpha(getAlpha(opacity))
        canvas.drawCircle(x, y, radius, sunPaint)
    }

    fun drawMoon(canvas: Canvas, x: Float, y: Float, radius: Float, image: Bitmap, isBelowHorizon: Boolean) {
        imagePaint.colorFilter = if (isBelowHorizon) lowMoonFilter else null
        drawImage(canvas, x, y, radius, image)
        imagePaint.colorFilter = null
    }

    private fun drawImage(canvas: Canvas, x: Float, y: Float, radius: Float, image: Bitmap) {
        imageBounds.set(x - radius, y - radius, x + radius, y + radius)
        canvas.drawBitmap(image, null, imageBounds, imagePaint)
    }

    fun isSunUp(sunAltitude: Float): Boolean {
        return sunAltitude > SUNSET_ALTITUDE
    }

    private fun getGlowAlpha(sunAltitude: Float): Int {
        if (!showAtmosphere) {
            return 0
        }
        val fade = (sunAltitude - SUNSET_ALTITUDE) / GLOW_FADE_DEGREES
        return getAlpha(0.38f * fade.coerceIn(0f, 1f))
    }

    private fun getAlpha(opacity: Float): Int {
        return (opacity * 255).roundToInt()
    }

    private fun dp(value: Float): Float {
        return Resources.dp(context, value)
    }

    companion object {
        const val TWILIGHT_DEGREES = 18f

        // WHY: The altitude is of the center of the sun and already includes refraction, so it sets half a sun lower
        private const val SUNSET_ALTITUDE = -0.27f
        private const val DEGREES_PER_BAND = 6f
        private const val GLOW_RADIUS_DP = 80f
        private const val GLOW_FADE_DEGREES = 8f
        private const val HALO_ALPHA = 190
        private val LOW_SUN_COLOR = Color.rgb(208, 173, 71)
        private val LOW_MOON_TINT = Color.rgb(150, 150, 150)
        private val SUN_GLOW_COLOR = Color.rgb(255, 240, 190)
        private val SUN_PATH_COLOR = Color.argb(230, 255, 231, 150)
        private val LOW_SUN_PATH_COLOR = Color.argb(191, 255, 221, 85)
        val DARK_LABEL_COLOR = Color.rgb(15, 39, 64)
    }
}

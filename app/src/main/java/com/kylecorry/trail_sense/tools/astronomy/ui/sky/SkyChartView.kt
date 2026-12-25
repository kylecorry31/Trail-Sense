package com.kylecorry.trail_sense.tools.astronomy.ui.sky

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import androidx.core.graphics.withClip
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.science.astronomy.CelestialTrack
import com.kylecorry.sol.science.astronomy.units.CelestialObservation
import com.kylecorry.trail_sense.shared.declination.DeclinationUtils
import com.kylecorry.trail_sense.shared.views.TimeRangeView
import com.kylecorry.trail_sense.shared.views.TimelineView
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.Sky
import java.time.Instant
import kotlin.math.abs

class SkyChartView(context: Context, attrs: AttributeSet?) : TimeRangeView(context, attrs, INSET_DP) {

    /**
     * Whether to show the hours, events, and a line at the time, for when there isn't a timeline next to it
     */
    var showTime = false

    /**
     * The lowest pixel of what is shown on top of the sky
     */
    var headerBottom = 0f
        set(value) {
            field = value
            invalidate()
        }

    private var sky: Sky? = null
    private var images: SkyImages? = null
    private var declination = 0f

    private val painter = SkyPainter(context)
    private val formatter = SkyFormatter(context)
    private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val sunPath = Path()
    private val moonPath = Path()
    private val bodyRadius = dp(BODY_RADIUS_DP)

    private var horizon = 0f
    private var pixelsPerDegree = 1f

    /**
     * @param declination the declination to subtract from true north
     */
    fun show(
        sky: Sky,
        time: Instant,
        images: SkyImages,
        period: Range<Instant>,
        declination: Float,
        showAtmosphere: Boolean
    ) {
        this.sky = sky
        this.images = images
        this.declination = declination
        painter.showAtmosphere = showAtmosphere
        show(period, time, SkyTimeline.getEvents(sky))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val sky = sky ?: return
        val images = images ?: return
        val eventTop = height - hoursHeight - eventIconSize
        val bottom = if (showTime) eventTop - dp(6f) else height.toFloat()
        val top = (headerBottom + dp(8f)).coerceAtMost(bottom * 0.6f)
        horizon = (top + bottom) / 2
        pixelsPerDegree = (bottom - top) / 2 / MAX_ALTITUDE

        val x = getX(time)
        val sun = sky.sun.getPosition(time)
        val moon = sky.moon.getPosition(time)
        updatePath(sunPath, sky.sun)
        updatePath(moonPath, sky.moon)

        painter.drawSky(canvas, sun.altitude, headerBottom, horizon)
        painter.drawGround(canvas, horizon, bottom)
        painter.drawTwilightLines(canvas, horizon, pixelsPerDegree)
        painter.drawHorizon(canvas, horizon)
        canvas.withClip(0f, 0f, width.toFloat(), horizon) {
            painter.drawPaths(canvas, sunPath, moonPath, isBelowHorizon = false)
            drawTime(canvas, x, top, bottom)
            painter.drawMoon(canvas, x, getY(moon), bodyRadius, images.moon, isBelowHorizon = false)
            painter.drawSun(canvas, x, getY(sun), bodyRadius, sun.altitude, images.sun)
        }
        canvas.withClip(0f, horizon, width.toFloat(), height.toFloat()) {
            painter.drawPaths(canvas, sunPath, moonPath, isBelowHorizon = true)
            drawTime(canvas, x, top, bottom)
            painter.drawMoon(canvas, x, getY(moon), bodyRadius, images.moon, isBelowHorizon = true)
            painter.drawLowSun(canvas, x, getY(sun), bodyRadius)
        }
        drawLabels(canvas, x, sun, moon)
        if (showTime) {
            drawEvents(canvas, eventTop)
            drawHours(canvas)
        }
    }

    private fun drawTime(canvas: Canvas, x: Float, top: Float, bottom: Float) {
        if (showTime) {
            canvas.drawRect(x - dp(1f), top, x + dp(1f), bottom, timePaint)
        }
    }

    private fun updatePath(path: Path, track: CelestialTrack) {
        path.rewind()
        val step = dp(4f)
        var x = 0f
        while (x < width + step) {
            val y = getY(track.getPosition(getTime(x)))
            if (path.isEmpty) path.moveTo(x, y) else path.lineTo(x, y)
            x += step
        }
    }

    private fun drawLabels(canvas: Canvas, x: Float, sun: CelestialObservation, moon: CelestialObservation) {
        painter.labelPaint.color = Color.WHITE
        if (painter.isSunUp(sun.altitude)) {
            drawPosition(canvas, x, sun)
        } else {
            val text = formatter.formatBelowHorizon(sun)
            painter.drawLabelBeside(canvas, text, x, getY(sun), bodyRadius, SkyColors.NIGHT)
        }
        if (moon.altitude > 1 && abs(getY(sun) - getY(moon)) > painter.labelHeight) {
            drawPosition(canvas, x, moon)
        }
    }

    private fun drawPosition(canvas: Canvas, x: Float, position: CelestialObservation) {
        val azimuth = DeclinationUtils.fromTrueNorthBearing(position.azimuth, declination)
        val text = formatter.formatPosition(position.copy(azimuth = azimuth))
        painter.drawLabelBeside(canvas, text, x, getY(position), bodyRadius, SkyPainter.DARK_LABEL_COLOR)
    }

    private fun getY(position: CelestialObservation): Float {
        return horizon - position.altitude * pixelsPerDegree
    }

    companion object {
        private const val PANEL_MARGIN_DP = 8f

        // WHY: The panel has a margin, so this lines the chart up with the timeline inside of it
        private const val INSET_DP = TimelineView.INSET_DP + PANEL_MARGIN_DP
        private const val MAX_ALTITUDE = 95f
        private const val BODY_RADIUS_DP = 10f
    }
}

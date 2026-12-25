package com.kylecorry.trail_sense.tools.astronomy.ui.sky

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.core.graphics.withClip
import androidx.core.view.ViewCompat
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.sol.math.trigonometry.Trigonometry
import com.kylecorry.sol.science.astronomy.locators.Planet
import com.kylecorry.sol.science.astronomy.stars.STAR_CATALOG
import com.kylecorry.sol.science.astronomy.units.CelestialObservation
import com.kylecorry.sol.units.Bearing
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.views.AdjustableView
import com.kylecorry.trail_sense.shared.views.HorizontalDragListener
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.SkyEvent
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.SkyPlanet
import com.kylecorry.trail_sense.tools.astronomy.ui.format.PlanetMapper
import com.kylecorry.trail_sense.tools.astronomy.ui.sky.DirectionFrame.Companion.STARS_SUN_ALTITUDE
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

class SkyView(context: Context, attrs: AttributeSet?) : AdjustableView(context, attrs) {

    var onLookAround: (isLookingAround: Boolean) -> Unit = {}

    /**
     * The lowest pixel of what is shown on top of the sky
     */
    var headerBottom = 0f
        set(value) {
            field = value
            invalidate()
        }

    var animateMeteors = true
        set(value) {
            field = value
            invalidate()
        }

    private lateinit var frame: DirectionFrame
    private var images: SkyImages? = null
    private var event: SkyEvent? = null

    private var defaultAzimuth = 180f
    private var azimuth = defaultAzimuth
    private var lookOffset = 0f
    private var turnAnimator: ValueAnimator? = null

    private var projection = SkyProjection(azimuth, 1f, 0f, 90f, 1f, 1f)

    private val painter = SkyPainter(context)
    private val meteorPainter = MeteorPainter(context)
    private val formatter = SkyFormatter(context)
    private val directionFormatter = FormatService.getInstance(context)
    private val textColor = Resources.androidTextColorPrimary(context)
    private val labelPaint = painter.labelPaint
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val planetMapper = PlanetMapper(context)
    private val planetPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val planetNamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = Resources.sp(context, 12f) }
    private val scalePaint = Paint().apply {
        strokeWidth = dp(1f)
        color = textColor.withAlpha(150)
    }
    private val sunPath = Path()
    private val moonPath = Path()
    private val bodyRadius = dp(BODY_RADIUS_DP)
    private val labelHeight = painter.labelHeight
    private val scaleHeight = labelHeight + dp(10f)

    init {
        contentDescription = context.getString(R.string.direction)
        setOnTouchListener(HorizontalDragListener(this) { _, distance -> look(-distance / projection.pixelsPerDegree) })
    }

    /**
     * @param event the event to look at
     */
    fun show(frame: DirectionFrame, images: SkyImages, event: SkyEvent?) {
        val isFirst = !::frame.isInitialized
        this.frame = frame
        painter.showAtmosphere = frame.showAtmosphere
        this.images = images
        val isNewEvent = isFirst || this.event != event
        this.event = event

        val newAzimuth = getDefaultAzimuth(event)
        if (newAzimuth != defaultAzimuth) {
            defaultAzimuth = newAzimuth
            if (isNewEvent) {
                faceDefaultDirection(!isFirst)
            } else if (turnAnimator?.isRunning != true) {
                azimuth = getTurnedAzimuth()
            }
        }
        updateDescription()
        invalidate()
    }

    fun faceDefaultDirection(animate: Boolean = true) {
        if (lookOffset != 0f) {
            lookOffset = 0f
            onLookAround(false)
        }
        turnAnimator?.cancel()
        if (!animate || !ValueAnimator.areAnimatorsEnabled()) {
            azimuth = defaultAzimuth
            updateDescription()
            invalidate()
            return
        }
        val start = azimuth
        turnAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = TURN_ANIMATION_MILLIS
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                val turn = Trigonometry.deltaAngle(start, defaultAzimuth) * it.animatedValue as Float
                azimuth = Bearing.getBearing(start + turn)
                invalidate()
            }
            start()
        }
        updateDescription()
    }

    private fun getDefaultAzimuth(event: SkyEvent?): Float {
        if (event != null) {
            val position = event.shower?.let(frame::getRadiant) ?: frame.toDisplayed(event.position)
            return position.azimuth.value
        }
        return if (frame.sky.isSunHighestInNorth) 0f else 180f
    }

    private fun look(degrees: Float) {
        turnAnimator?.cancel()
        val wasLookingAround = lookOffset != 0f
        lookOffset = Trigonometry.deltaAngle(0f, lookOffset + degrees)
        azimuth = getTurnedAzimuth()
        if (!wasLookingAround) {
            onLookAround(true)
        }
        updateDescription()
        invalidate()
    }

    private fun getTurnedAzimuth(): Float {
        return Bearing.getBearing(defaultAzimuth + lookOffset)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        turnAnimator?.cancel()
        azimuth = getTurnedAzimuth()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val images = images ?: return
        val groundBottom = height - scaleHeight
        val twilightHeight = SkyPainter.TWILIGHT_DEGREES * dp(TWILIGHT_DP_PER_DEGREE)
        val groundHeight = ((groundBottom - headerBottom) * GROUND_PERCENT).coerceAtLeast(twilightHeight)
        val horizon = groundBottom - groundHeight
        val top = (headerBottom + bodyRadius + dp(4f)).coerceAtMost(horizon * 0.75f)
        projection = SkyProjection(
            azimuth,
            width.toFloat(),
            top,
            frame.highestAltitude,
            horizon,
            dp(TWILIGHT_DP_PER_DEGREE)
        )

        val sun = frame.toDisplayed(frame.sky.sun.getPosition(frame.time))
        val moon = frame.toDisplayed(frame.sky.moon.getPosition(frame.time))
        updatePath(sunPath, frame.sunPath)
        updatePath(moonPath, frame.moonPath)

        canvas.withClip(0f, 0f, width.toFloat(), horizon) {
            painter.drawSky(canvas, sun.altitude, headerBottom, horizon)
            drawStars(canvas, sun.altitude, if (moon.altitude > 0) images.moonIllumination / 100 else 0f)
            painter.drawPaths(canvas, sunPath, moonPath, isBelowHorizon = false)
            drawPlanets(canvas, sun.altitude, moon)
            drawMoon(canvas, moon, images.moon, isBelowHorizon = false)
            drawSun(canvas, sun, images.sun)
            drawShowers(canvas, sun)
            drawLabels(canvas, sun, moon)
        }

        painter.drawGround(canvas, horizon, groundBottom)
        drawTwilight(canvas, sun, moon, images.moon, groundBottom)
        painter.drawHorizon(canvas, horizon)
        drawCompassScale(canvas)
    }

    private fun drawStars(canvas: Canvas, sunAltitude: Float, moonlight: Float) {
        val positions = frame.stars
        for (i in positions.indices) {
            val position = positions[i]
            val x = projection.getX(position)
            val y = projection.getY(position)
            val isUp = position.altitude >= 0 && projection.isInFront(position)
            val isOnScreen = x in 0f..width.toFloat() && y >= 0
            if (!isUp || !isOnScreen) {
                continue
            }
            val magnitude = STAR_CATALOG[i].magnitude
            val size = ((5.8f - magnitude) / 6).coerceIn(0f, 1f)
            val visibility = getVisibility(magnitude, sunAltitude)
            val washout = if (frame.showAtmosphere && magnitude > 3) 1 - 0.75f * moonlight else 1f
            val haze = if (frame.showAtmosphere) (position.altitude / 12).coerceIn(0.25f, 1f) else 1f
            val opacity = visibility * washout * haze * getHeaderOpacity(y) * (0.16f + 0.84f * sqrt(size))
            starPaint.color = frame.starColors[i].withAlpha((opacity * 255).roundToInt())
            canvas.drawCircle(x, y, dp(0.38f + 1.5f * size * size + 0.3f * size), starPaint)
        }
    }

    private fun getHeaderOpacity(y: Float): Float {
        return (1 - (headerBottom - y) / dp(HEADER_FADE_DP)).coerceIn(HEADER_STAR_OPACITY, 1f)
    }

    private fun getVisibility(magnitude: Float, sunAltitude: Float): Float {
        return ((STARS_SUN_ALTITUDE - sunAltitude - magnitude.coerceAtLeast(0f) * 2) / 4).coerceIn(0f, 1f)
    }

    private fun drawPlanets(canvas: Canvas, sunAltitude: Float, moon: CelestialObservation) {
        val moonX = projection.getX(moon)
        val moonY = projection.getY(moon)
        val usedAreas = listOfNotNull(
            RectF(moonX - bodyRadius, moonY - bodyRadius, moonX + bodyRadius, moonY + bodyRadius),
            getLabelPosition(moon)?.let { getLabelArea(formatter.formatPosition(moon), it.x, it.y) }
        ).toMutableList()
        for (planet in frame.sky.planets) {
            val position = frame.toDisplayed(planet.track.getPosition(frame.time))
            val opacity = getVisibility(planet.magnitude, sunAltitude)
            if (opacity > 0 && position.altitude > 0 && projection.isInFront(position)) {
                drawPlanet(canvas, planet, position, opacity, usedAreas)
            }
        }
    }

    private fun drawPlanet(
        canvas: Canvas,
        planet: SkyPlanet,
        position: CelestialObservation,
        opacity: Float,
        usedAreas: MutableList<RectF>
    ) {
        val x = projection.getX(position)
        val y = projection.getY(position)
        val isInHeader = y - labelHeight / 2 < headerBottom
        val alpha = (255 * opacity * getHeaderOpacity(y)).roundToInt()
        val radius = dp(PLANET_RADIUS_DP)
        planetPaint.color = (PLANET_COLORS[planet.planet] ?: Color.WHITE).withAlpha(alpha)
        canvas.drawCircle(x, y, radius, planetPaint)

        val name = planetMapper.getName(planet.planet)
        val nameWidth = planetNamePaint.measureText(name)
        val offset = radius + dp(5f)
        val left = if (x + offset + nameWidth < width - dp(8f)) x + offset else x - offset - nameWidth
        val area = RectF(left, y - labelHeight / 2, left + nameWidth, y + labelHeight / 2)
        val isOnScreen = x in 0f..width.toFloat() && !isInHeader && area.bottom <= projection.horizon
        if (isOnScreen && usedAreas.none { RectF.intersects(it, area) }) {
            planetNamePaint.color = Color.WHITE.withAlpha((alpha * PLANET_NAME_OPACITY).roundToInt())
            painter.drawTextWithHalo(canvas, name, left, y, planetNamePaint, SkyPainter.DARK_LABEL_COLOR)
            usedAreas.add(area)
        }
    }

    private fun updatePath(path: Path, positions: List<CelestialObservation>) {
        path.rewind()
        var lastX: Float? = null
        for (position in positions) {
            if (!projection.isInFront(position)) {
                lastX = null
                continue
            }
            val x = projection.getX(position)
            val y = projection.getY(position)
            if (lastX == null || abs(x - lastX) > width / 2) path.moveTo(x, y) else path.lineTo(x, y)
            lastX = x
        }
    }

    private fun drawMoon(canvas: Canvas, moon: CelestialObservation, image: Bitmap, isBelowHorizon: Boolean) {
        if (projection.isInFront(moon)) {
            painter.drawMoon(canvas, projection.getX(moon), projection.getY(moon), bodyRadius, image, isBelowHorizon)
        }
    }

    private fun drawSun(canvas: Canvas, sun: CelestialObservation, eclipse: Bitmap?) {
        if (projection.isInFront(sun)) {
            painter.drawSun(
                canvas,
                projection.getX(sun),
                projection.getY(sun),
                bodyRadius,
                sun.altitude,
                eclipse
            )
        }
    }

    private fun drawShowers(canvas: Canvas, sun: CelestialObservation) {
        if (sun.altitude > SHOWER_SUN_ALTITUDE) {
            return
        }
        val events = event?.let(::listOf) ?: frame.sky.eventsOnDate
        for (shower in events.mapNotNull { it.shower }) {
            val radiant = frame.getRadiant(shower)
            if (radiant.altitude > 0 && projection.isInFront(radiant)) {
                drawShower(canvas, radiant)
            }
        }
    }

    private fun drawShower(canvas: Canvas, radiant: CelestialObservation) {
        val x = projection.getX(radiant)
        val y = projection.getY(radiant)
        if (animateMeteors && ValueAnimator.areAnimatorsEnabled()) {
            meteorPainter.draw(canvas, x, y, headerBottom, drawingTime % METEOR_LOOP_MILLIS / 1000f)
            postInvalidateDelayed(METEOR_FRAME_MILLIS)
        } else {
            meteorPainter.draw(canvas, x, y, headerBottom, null)
        }
        if (x < 0 || x > width) {
            return
        }
        val text = if (event == null) {
            context.getString(R.string.meteor_shower)
        } else {
            formatter.formatPosition(radiant)
        }
        val offset = dp(50f)
        val isRoomBelow = y + offset + labelHeight / 2 < projection.horizon
        drawLabel(canvas, text, x, if (isRoomBelow) y + offset else y - offset)
    }

    private fun drawLabels(canvas: Canvas, sun: CelestialObservation, moon: CelestialObservation) {
        val sunLabel = getLabelPosition(sun)
        val moonLabel = getLabelPosition(moon)
        if (sunLabel != null) {
            drawLabel(canvas, formatter.formatPosition(sun), sunLabel.x, sunLabel.y)
        }
        val isOverlapping = sunLabel != null && moonLabel != null &&
                abs(sunLabel.x - moonLabel.x) < dp(72f) &&
                abs(sunLabel.y - moonLabel.y) < 2 * bodyRadius + labelHeight
        if (moonLabel != null && !isOverlapping) {
            drawLabel(canvas, formatter.formatPosition(moon), moonLabel.x, moonLabel.y)
        }
    }

    /**
     * @return the center of the label, or null if the label isn't in view
     */
    private fun getLabelPosition(position: CelestialObservation): PixelCoordinate? {
        val x = projection.getX(position)
        if (position.altitude < 1 || !projection.isInFront(position) || x !in 0f..width.toFloat()) {
            return null
        }
        val offset = bodyRadius + dp(5f) + labelHeight / 2
        val y = projection.getY(position)
        val isRoomAbove = y - offset - labelHeight / 2 > headerBottom
        return PixelCoordinate(x, if (isRoomAbove) y - offset else y + offset)
    }

    private fun drawLabel(canvas: Canvas, text: String, x: Float, y: Float) {
        labelPaint.color = Color.WHITE
        val center = getLabelArea(text, x, y).centerX()
        painter.drawTextWithHalo(canvas, text, center, y, labelPaint, SkyPainter.DARK_LABEL_COLOR)
    }

    private fun getLabelArea(text: String, x: Float, y: Float): RectF {
        val halfWidth = labelPaint.measureText(text) / 2 + dp(8f)
        val center = x.coerceIn(halfWidth, maxOf(halfWidth, width - halfWidth))
        return RectF(center - halfWidth, y - labelHeight / 2, center + halfWidth, y + labelHeight / 2)
    }

    private fun drawTwilight(
        canvas: Canvas,
        sun: CelestialObservation,
        moon: CelestialObservation,
        moonImage: Bitmap,
        groundBottom: Float
    ) {
        val horizon = projection.horizon
        val pixelsPerDegree = dp(TWILIGHT_DP_PER_DEGREE)
        painter.drawTwilightLines(canvas, horizon, pixelsPerDegree)

        val sunX = projection.getX(sun)
        val sunY = projection.getY(sun)
        val isSunCutOff = sunY + bodyRadius > groundBottom

        canvas.withClip(0f, horizon, width.toFloat(), groundBottom) {
            painter.drawPaths(canvas, sunPath, moonPath, isBelowHorizon = true)
            drawMoon(canvas, moon, moonImage, isBelowHorizon = true)
            if (projection.isInFront(sun)) {
                painter.drawLowSun(canvas, sunX, sunY, bodyRadius)
            }
        }

        painter.drawTwilightNames(canvas, sun.altitude, sunX, horizon, pixelsPerDegree)
        if (!painter.isSunUp(sun.altitude) && !isSunCutOff && projection.isInFront(sun)) {
            labelPaint.color = Color.WHITE
            val text = formatter.formatBelowHorizon(sun)
            painter.drawLabelBeside(canvas, text, sunX, sunY, bodyRadius, SkyColors.NIGHT)
        }
    }

    private fun drawCompassScale(canvas: Canvas) {
        val bottom = height - dp(6f)
        labelPaint.color = textColor
        for (azimuth in 0 until 360 step 5) {
            val position = CelestialObservation(Bearing.from(azimuth.toFloat()), 0f)
            if (!projection.isInFront(position)) {
                continue
            }
            val x = projection.getX(position)
            if (azimuth % 90 == 0) {
                val text = directionFormatter.formatDirection(position.azimuth.direction)
                val halfWidth = labelPaint.measureText(text) / 2
                if (x > halfWidth && x < width - halfWidth) {
                    canvas.drawText(text, x, bottom - labelPaint.fontMetrics.descent, labelPaint)
                }
            } else {
                val length = dp(if (azimuth % 45 == 0) 9f else 4f)
                canvas.drawLine(x, bottom - length, x, bottom, scalePaint)
            }
        }
    }

    private fun updateDescription() {
        val azimuth = Bearing.from(defaultAzimuth + lookOffset)
        ViewCompat.setStateDescription(this, directionFormatter.formatDirection(azimuth.direction))
    }

    override fun adjust(isForward: Boolean) {
        look(if (isForward) ACCESSIBILITY_STEP else -ACCESSIBILITY_STEP)
    }

    companion object {
        private const val BODY_RADIUS_DP = 11f
        private const val GROUND_PERCENT = 0.27f
        private const val TWILIGHT_DP_PER_DEGREE = 2.5f
        private const val TURN_ANIMATION_MILLIS = 650L
        private const val ACCESSIBILITY_STEP = 45f
        private const val SHOWER_SUN_ALTITUDE = -8f
        private const val HEADER_FADE_DP = 32f
        private const val HEADER_STAR_OPACITY = 0.35f
        private const val METEOR_FRAME_MILLIS = 33L

        // WHY: A float of the full uptime is too imprecise for smooth motion
        private const val METEOR_LOOP_MILLIS = 3_600_000L
        private const val PLANET_RADIUS_DP = 3f
        private const val PLANET_NAME_OPACITY = 0.85f
        private val PLANET_COLORS = mapOf(
            Planet.Venus to Color.rgb(255, 253, 240),
            Planet.Jupiter to Color.rgb(255, 236, 205),
            Planet.Mars to Color.rgb(255, 150, 105),
            Planet.Saturn to Color.rgb(245, 220, 160)
        )
    }
}

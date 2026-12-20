package com.kylecorry.trail_sense.tools.navigation.ui

import android.graphics.Color
import androidx.annotation.ColorInt
import com.kylecorry.andromeda.canvas.ICanvasDrawer
import com.kylecorry.andromeda.canvas.StrokeCap
import com.kylecorry.andromeda.core.units.PixelCoordinate
import kotlin.math.cos
import kotlin.math.sin

class CompassDial(
    private val center: PixelCoordinate,
    private val tickRadius: Float,
    private val backgroundRadius: Float = tickRadius,
    @ColorInt private val backgroundColor: Int,
    @ColorInt private val tickColor: Int,
    @ColorInt private val cardinalTickColor: Int = tickColor,
    private val hideTrueCardinalTicks: Boolean = false,
    tickLength: Float = 1f,
    cardinalTickLength: Float = tickLength,
    showMinorTicks: Boolean = false,
    private val bezelThickness: Float = 0f,
    @ColorInt private val bezelColor: Int = backgroundColor
) {

    private val tickThicknessDp = 2f

    private val minorTicks = if (showMinorTicks) tickLines(tickLength / 2, 5, 15) else null
    private val ticks = tickLines(tickLength, 15, 45)
    private val cardinalTicks = tickLines(cardinalTickLength, 45)

    private fun tickLines(length: Float, spacing: Int, skipEvery: Int? = null): FloatArray {
        val angles = (0 until 360 step spacing).filterNot {
            (hideTrueCardinalTicks && it % 90 == 0) || (skipEvery != null && it % skipEvery == 0)
        }
        val innerRadius = tickRadius - length / 2
        val outerRadius = tickRadius + length / 2
        val lines = FloatArray(angles.size * 4)
        angles.forEachIndexed { i, angle ->
            val radians = Math.toRadians(angle.toDouble())
            val dx = cos(radians).toFloat()
            val dy = sin(radians).toFloat()
            lines[i * 4] = center.x + dx * innerRadius
            lines[i * 4 + 1] = center.y + dy * innerRadius
            lines[i * 4 + 2] = center.x + dx * outerRadius
            lines[i * 4 + 3] = center.y + dy * outerRadius
        }
        return lines
    }

    fun draw(drawer: ICanvasDrawer, drawTicks: Boolean = true, drawBackground: Boolean = true) {
        val hasBackground = drawBackground && (Color.alpha(backgroundColor) > 0 || bezelThickness > 0f)
        if (!drawTicks && !hasBackground) {
            return
        }

        val cardinalTickThicknessDp = tickThicknessDp * 1.5f

        drawer.opacity(255)
        drawer.noStroke()
        drawer.fill(backgroundColor)
        if (drawBackground) {
            drawer.circle(center.x, center.y, backgroundRadius * 2)
            if (bezelThickness > 0f) {
                drawer.push()
                drawer.noFill()
                drawer.stroke(bezelColor)
                drawer.strokeWeight(bezelThickness)
                drawer.circle(center.x, center.y, (backgroundRadius + bezelThickness / 2f) * 2)
                drawer.pop()
            }
        }

        if (!drawTicks) return

        drawer.push()
        drawer.strokeCap(StrokeCap.Square)
        drawer.noFill()
        if (minorTicks != null) {
            drawer.stroke(tickColor)
            drawer.strokeWeight(drawer.dp(1f))
            drawer.lines(minorTicks)
        }
        drawer.stroke(Color.BLACK)
        drawer.strokeWeight(drawer.dp(tickThicknessDp + 1))
        drawer.lines(ticks)
        drawer.strokeWeight(drawer.dp(cardinalTickThicknessDp + 1))
        drawer.lines(cardinalTicks)

        drawer.stroke(tickColor)
        drawer.strokeWeight(drawer.dp(tickThicknessDp))
        drawer.lines(ticks)
        drawer.stroke(cardinalTickColor)
        drawer.strokeWeight(drawer.dp(cardinalTickThicknessDp))
        drawer.lines(cardinalTicks)
        drawer.pop()
    }

}

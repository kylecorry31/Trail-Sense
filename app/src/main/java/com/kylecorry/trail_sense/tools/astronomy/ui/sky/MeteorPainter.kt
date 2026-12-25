package com.kylecorry.trail_sense.tools.astronomy.ui.sky

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.sol.math.trigonometry.Trigonometry.cosDegrees
import com.kylecorry.sol.math.trigonometry.Trigonometry.sinDegrees
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Draws meteors coming out of the radiant of a meteor shower
 */
class MeteorPainter(private val context: Context) {

    private class Meteor(
        val angle: Float,
        val distance: Float,
        val brightness: Float,
        val thickness: Float,
        val seconds: Float,
        val delay: Float
    )

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

    private val meteors = Random(SEED).let { random ->
        List(COUNT) {
            Meteor(
                random.nextFloat() * 360,
                dp(8 + random.nextFloat() * 51),
                0.55f + 0.45f * random.nextFloat(),
                dp(0.9f + 0.9f * random.nextFloat()),
                1 / (0.16f + 0.08f * random.nextFloat()),
                random.nextFloat()
            )
        }
    }

    /**
     * @param x the pixel of the radiant
     * @param y the pixel of the radiant
     * @param fadeTop the pixel that the meteors are fully faded out at
     * @param seconds the time of the animation, or null to draw them without an animation
     */
    fun draw(canvas: Canvas, x: Float, y: Float, fadeTop: Float, seconds: Float?) {
        for (meteor in meteors) {
            val percent = if (seconds == null) {
                meteor.delay
            } else {
                (seconds / meteor.seconds + meteor.delay) % 1 / VISIBLE_PERCENT
            }
            if (percent > 1) {
                continue
            }
            val length = dp(5f) + meteor.distance * 0.42f
            val head = meteor.distance + length * (0.4f + percent * 0.9f)
            val tail = maxOf(meteor.distance, head - length)
            val headX = x + cosDegrees(meteor.angle) * head
            val headY = y + sinDegrees(meteor.angle) * head
            val tailX = x + cosDegrees(meteor.angle) * tail
            val tailY = y + sinDegrees(meteor.angle) * tail
            val fade = ((minOf(headY, tailY) - fadeTop) / dp(60f)).coerceIn(0f, 1f)
            val opacity = sinDegrees(percent * 180) * meteor.brightness * fade
            paint.strokeWidth = meteor.thickness
            paint.shader = LinearGradient(
                tailX,
                tailY,
                headX,
                headY,
                TAIL_COLOR,
                Color.WHITE.withAlpha((opacity * 255).roundToInt()),
                Shader.TileMode.CLAMP
            )
            canvas.drawLine(tailX, tailY, headX, headY, paint)
        }
    }

    private fun dp(value: Float): Float {
        return Resources.dp(context, value)
    }

    private companion object {
        const val COUNT = 34
        const val VISIBLE_PERCENT = 0.4f
        const val SEED = 1
        val TAIL_COLOR = Color.argb(0, 190, 220, 255)
    }
}

package com.kylecorry.trail_sense.tools.astronomy.ui.sky

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.ContextThemeWrapper
import android.view.View
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.test_utils.TestUtils
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.SkyCalculator
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyViewTest {

    private val context = ContextThemeWrapper(TestUtils.context, R.style.AppTheme)
    private val location = Coordinate(42.36, -71.06)

    @Test
    fun canDrawWhenALabelIsWiderThanTheView() {
        val solarNoon = Instant.parse("2024-06-21T16:46:00Z")

        val labels = draw(solarNoon, widthDp = 30f, heightDp = 300f)

        assertTrue(labels.isNotEmpty())
    }

    @Test
    fun doesNotDrawPlanetNamesOverTheMoonLabel() {
        val time = Instant.parse("2026-12-25T02:30:00Z")

        for (headerBottom in 100..150 step 5) {
            val labels = draw(time, widthDp = 360f, heightDp = 275f, headerBottomDp = headerBottom.toFloat())

            val moon = labels.first { it.text.contains("°") }
            assertFalse(labels.any { it.text != moon.text && RectF.intersects(it.area, moon.area) })
        }
    }

    @Test
    fun hidesTheSunLabelBeforeItIsCutOff() {
        val sunset = Instant.parse("2026-12-24T21:20:00Z")
        val below = context.getString(R.string.degrees_below_horizon, "")
        val groundBottom = Resources.dp(context, 275f) - SkyPainter(context).labelHeight - Resources.dp(context, 10f)

        val labels = (0L..180L step 5).map { minutes ->
            draw(sunset.plusSeconds(minutes * 60), widthDp = 360f, heightDp = 275f, headerBottomDp = 120f)
                .filter { it.text.endsWith(below) }
        }

        assertTrue(labels.first().isNotEmpty())
        assertTrue(labels.last().isEmpty())
        assertTrue(labels.flatten().all { it.isOpaque && it.area.bottom <= groundBottom })
    }

    private fun draw(time: Instant, widthDp: Float, heightDp: Float, headerBottomDp: Float = 0f): List<Label> {
        val sky = runBlocking { SkyCalculator().getSky(location, time.atZone(ZoneId.systemDefault()).toLocalDate()) }
        val width = Resources.dp(context, widthDp).toInt()
        val height = Resources.dp(context, heightDp).toInt()
        val canvas = LabelCanvas(Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888))
        TestUtils.onMain {
            val view = SkyView(context, null)
            view.headerBottom = Resources.dp(context, headerBottomDp)
            view.show(
                DirectionFrame(sky, time, 0f, showAtmosphere = true),
                SkyImageFactory(context).getSky(sky, time),
                null
            )
            view.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, width, height)
            view.draw(canvas)
        }
        return canvas.labels
    }

    private class Label(val text: String, val area: RectF, val isOpaque: Boolean)

    private class LabelCanvas(bitmap: Bitmap) : Canvas(bitmap) {
        val labels = mutableListOf<Label>()

        override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
            super.drawText(text, x, y, paint)
            if (paint.style != Paint.Style.FILL) {
                return
            }
            val width = paint.measureText(text)
            val left = when (paint.textAlign) {
                Paint.Align.LEFT -> x
                Paint.Align.CENTER -> x - width / 2
                else -> x - width
            }
            val area = RectF(left, y + paint.fontMetrics.ascent, left + width, y + paint.fontMetrics.descent)
            labels.add(Label(text, area, paint.alpha == 255))
        }
    }
}

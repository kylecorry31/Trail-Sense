package com.kylecorry.trail_sense.tools.astronomy.ui.sky

import android.graphics.Bitmap
import android.graphics.Canvas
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
import org.junit.Test

class SkyViewTest {

    private val context = ContextThemeWrapper(TestUtils.context, R.style.AppTheme)

    @Test
    fun canDrawWhenALabelIsWiderThanTheView() {
        val time = Instant.parse("2024-06-21T16:46:00Z")
        val date = time.atZone(ZoneId.systemDefault()).toLocalDate()
        val sky = runBlocking { SkyCalculator().getSky(Coordinate(42.36, -71.06), date) }
        val width = Resources.dp(context, 30f).toInt()
        val height = Resources.dp(context, 300f).toInt()

        TestUtils.onMain {
            val view = SkyView(context, null)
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
            view.draw(Canvas(Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)))
        }
    }
}

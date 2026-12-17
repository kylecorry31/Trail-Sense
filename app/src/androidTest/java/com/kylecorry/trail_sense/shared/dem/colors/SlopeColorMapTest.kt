package com.kylecorry.trail_sense.shared.dem.colors

import android.graphics.Color
import com.kylecorry.andromeda.core.ui.Colors
import com.kylecorry.trail_sense.shared.colors.AppColor
import org.junit.Assert.assertEquals
import org.junit.Test

class SlopeColorMapTest {

    @Test
    fun changesColorAcrossHikingSlopes() {
        val map = GreenToRedSlopeColorMap()

        assertEquals(AppColor.Green.color, map.getSlopeColor(0f))
        assertEquals(AppColor.Yellow.color, map.getSlopeColor(10f))
        assertEquals(AppColor.Orange.color, map.getSlopeColor(20f))
        assertEquals(AppColor.Red.color, map.getSlopeColor(30f))
        assertEquals(Colors.interpolate(AppColor.Red.color, Color.BLACK, 0.5f), map.getSlopeColor(45f))
    }

    @Test
    fun keepsTheSteepestColorAboveTheScale() {
        listOf(GreenToRedSlopeColorMap(), WhiteToRedSlopeColorMap(), GrayscaleSlopeColorMap()).forEach {
            assertEquals(it.getSlopeColor(45f), it.getSlopeColor(90f))
        }
    }
}

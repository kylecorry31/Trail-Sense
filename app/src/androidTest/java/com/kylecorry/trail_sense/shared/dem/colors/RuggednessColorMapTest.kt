package com.kylecorry.trail_sense.shared.dem.colors

import com.kylecorry.andromeda.core.ui.Colors
import com.kylecorry.trail_sense.shared.colors.AppColor
import org.junit.Assert.assertEquals
import org.junit.Test

class RuggednessColorMapTest {

    @Test
    fun matchesTheColorOfEachCategory() {
        val map = RuggednessDefaultColorMap()

        assertEquals(AppColor.Green.color, map.getRuggednessColor(0f))
        assertEquals(middle(AppColor.Green, AppColor.Yellow), map.getRuggednessColor(0.08f))
        assertEquals(AppColor.Yellow.color, map.getRuggednessColor(0.116f))
        assertEquals(middle(AppColor.Yellow, AppColor.Orange), map.getRuggednessColor(0.239f))
        assertEquals(AppColor.Orange.color, map.getRuggednessColor(0.497f))
        assertEquals(middle(AppColor.Orange, AppColor.Red), map.getRuggednessColor(0.958f))
        assertEquals(AppColor.Red.color, map.getRuggednessColor(4.367f))
    }

    private fun middle(start: AppColor, end: AppColor): Int {
        return Colors.interpolate(start.color, end.color, 0.5f)
    }
}

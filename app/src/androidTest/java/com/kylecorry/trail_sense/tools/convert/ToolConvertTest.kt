package com.kylecorry.trail_sense.tools.convert

import androidx.test.uiautomator.Direction
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.click
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickQuickAction
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.input
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.scrollUntil
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.string
import com.kylecorry.trail_sense.test_utils.TestUtils
import com.kylecorry.trail_sense.test_utils.TestUtils.back
import com.kylecorry.trail_sense.test_utils.ToolTestBase
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import org.junit.Test

class ToolConvertTest : ToolTestBase(Tools.CONVERT) {
    @Test
    fun convertsCoordinates() {
        canConvertCoordinates()
    }

    @Test
    fun convertsUnitsAndBack() {
        // 1 m = 3.28084 ft, 1 ft = 0.3048 m
        convertsAndBack(R.string.distance, "1", R.string.unit_meters, R.string.unit_feet, "3.2808 ft", "0.3048 m")
        // 0 C * 9/5 + 32 = 32 F, (0 F - 32) * 5/9 = -17.7778 C
        convertsAndBack(R.string.temperature, "0", R.string.celsius, R.string.fahrenheit, "32 °F", "-17.7778 °C")
        // 1 L = 0.264172 US gal, 1 US gal = 3.785411 L
        convertsAndBack(R.string.volume, "1", R.string.liters, R.string.us_gallons, "0.2642 gal", "3.7854 l")
        // 1 kg = 2.204623 lb, 1 lb = 0.453592 kg
        convertsAndBack(R.string.weight, "1", R.string.kilograms, R.string.pounds, "2.2046 lb", "0.4536 kg")
        // 60 min / 60 = 1 h, 60 h * 60 = 3600 min
        convertsAndBack(R.string.time, "60", R.string.minutes, R.string.hours, "1 h", "3600 min")
    }

    @Test
    fun canConvertFromTheQuickAction() {
        TestUtils.openQuickActions()
        clickQuickAction(Tools.QUICK_ACTION_CONVERT)

        canConvertCoordinates()

        back()

        TestUtils.closeQuickActions()
    }

    private fun canConvertCoordinates() {
        input(R.id.utm, "42, -72")
        click(R.id.to_units)
        click(string(R.string.coordinate_format_usng))
        // UTM 19T 251535 E 4654131 N (transverse Mercator series, 4654130.9 rounded), 100 km square BG
        hasText(R.id.result, "19T BG 51535 54131")
    }

    private fun convertsAndBack(
        category: Int,
        amount: String,
        from: Int,
        to: Int,
        result: String,
        swappedResult: String
    ) {
        // The categories scroll horizontally, so the later ones start off screen
        scrollUntil(direction = Direction.RIGHT) {
            click(string(category))
        }
        hasText(string(from))
        input(R.id.unit_edit, amount)

        click(R.id.from_units)
        click(string(from))

        click(R.id.to_units)
        click(string(to))
        hasText(R.id.result, result)

        click(R.id.swap_btn)
        hasText(R.id.result, swappedResult)
    }
}

package com.kylecorry.trail_sense.tools.climate

import android.graphics.Point
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.click
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickOk
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickRightToolbarButton
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.input
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isChecked
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isNotChecked
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isVisible
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.scrollToStart
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.scrollUntil
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.string
import com.kylecorry.trail_sense.test_utils.TestUtils
import com.kylecorry.trail_sense.test_utils.TestUtils.pickDate
import com.kylecorry.trail_sense.test_utils.ToolTestBase
import com.kylecorry.trail_sense.test_utils.views.view
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import org.junit.Test

class ToolClimateTest : ToolTestBase(Tools.CLIMATE, Coordinate(42.0, -72.0)) {

    private fun selectLocationAndDate() {
        hasText(string(R.string.today))
        clickRightToolbarButton(R.id.climate_title)
        input(R.id.utm, "42, -72")
        input(R.id.elevation_input, "1000")
        clickRightToolbarButton(R.id.location_elevation_picker_title)

        click(R.id.date_btn)
        pickDate(2024, 8, 5)
    }

    private fun hasStat(cardId: Int, value: String, name: String) {
        hasText(cardId, value)
        hasText(cardId, name)
    }

    @Test
    fun showsTheClimateForADate() {
        selectLocationAndDate()

        scrollUntil {
            hasText(string(R.string.source_merra_2))
            hasStat(R.id.temperature_card, "83 °F / 60 °F", string(R.string.temperature))
            hasStat(R.id.precipitation_card, "3.7 in", string(R.string.weather_precipitation))
            hasStat(R.id.wind_card, "1.1 mph SW", string(R.string.weather_wind))
            hasStat(R.id.clouds_card, "42%", string(R.string.clouds))
        }
        isChecked(R.id.temperature_card)
        hasText(R.id.chart_selection, "Aug 5  83 °F / 60 °F")

        click(R.id.wind_card)
        hasText(R.id.chart_selection, "Aug 5  1.1 mph SW")
        isChecked(R.id.wind_card)
        isNotChecked(R.id.temperature_card)

        click(R.id.clouds_card)
        hasText(R.id.chart_selection, "Aug 5  42%")

        click(R.id.precipitation_card)
        hasText(R.id.chart_selection, "Aug  3.7 in monthly total")
        hasText(string(R.string.source_era5))

        scrollUntil {
            hasText(string(R.string.climate_continental))
            hasText(
                listOf(
                    string(R.string.climate_continental_description),
                    string(R.string.climate_no_dry_season_description),
                    string(R.string.climate_warm_summer_description)
                ).joinToString(" ")
            )
        }

        scrollUntil {
            hasText(string(R.string.ecology))
            hasText("Biting flies/mosquitoes")
            hasText("Active from April to October")
            hasText("Ticks")
            hasText("Active from March to November")
        }

        click("Ticks")
        hasText("Active from late March to mid November")
        clickOk()
    }

    @Test
    fun canChooseADateOnTheChart() {
        selectLocationAndDate()
        scrollUntil { isVisible(R.id.clouds_card) }

        slideAcrossChart()
        hasText(R.id.chart_selection, "Dec 31")

        click(R.id.climate_chart, xPercent = 0.25f, yPercent = 0.5f)
        hasText(R.id.chart_selection, "Mar ")

        click(R.id.precipitation_card)
        slideAcrossChart()
        hasText(R.id.chart_selection, "Dec")
        click(R.id.clouds_card)
        hasText(R.id.chart_selection, "Dec 15")

        scrollToStart(R.id.climate_scroll)
        hasText(R.id.date_btn, "December 15, 2024")
    }

    private fun slideAcrossChart() {
        val bounds = view(R.id.climate_chart).uiObject.visibleBounds
        val start = Point(bounds.centerX(), bounds.centerY())
        val end = Point(bounds.right - 1, bounds.centerY())
        // WHY: The last move of a swipe stops short of its end point, so hold there to reach it
        TestUtils.device.swipe(arrayOf(start, end, end), 20)
    }
}

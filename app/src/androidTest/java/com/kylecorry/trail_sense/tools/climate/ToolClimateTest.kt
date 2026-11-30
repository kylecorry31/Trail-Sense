package com.kylecorry.trail_sense.tools.climate

import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.click
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.input
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.scrollUntil
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.string
import com.kylecorry.trail_sense.test_utils.TestUtils.pickDate
import com.kylecorry.trail_sense.test_utils.ToolTestBase
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import org.junit.Test

class ToolClimateTest : ToolTestBase(Tools.CLIMATE, Coordinate(42.0, -72.0)) {

    private fun selectLocationAndDate() {
        hasText(string(R.string.today))
        input(R.id.utm, "42, -72")
        input(R.id.elevation_input, "1000")

        click(R.id.date_btn)
        pickDate(2024, 8, 5)
    }

    @Test
    fun showsTheTemperatureAndPrecipitationForADate() {
        selectLocationAndDate()

        hasText("83 °F / 60 °F")

        scrollUntil {
            hasText("Precipitation: 3.7 in monthly total")
        }
    }

    @Test
    fun showsTheWindAndCloudCoverForADate() {
        selectLocationAndDate()

        scrollUntil {
            hasText("Wind: 1.1 mph from SW")
        }

        scrollUntil {
            hasText("Cloud cover: 42%")
        }
    }

    @Test
    fun showsTheClimateZoneAndEcologyForADate() {
        selectLocationAndDate()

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

        val expectedActivityLines = listOf(
            "Biting flies/mosquitoes: Active from April to October",
            "Ticks: Active from March to November",
        )
        scrollUntil {
            hasText(string(R.string.ecology))
            expectedActivityLines.forEach { hasText(it) }
        }
    }
}

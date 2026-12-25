package com.kylecorry.trail_sense.tools.tides

import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.GPS_WAIT_FOR_TIMEOUT
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.click
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickOk
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickRightToolbarButton
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.input
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isChecked
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isNotVisible
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.not
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.scrollToEnd
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.string
import com.kylecorry.trail_sense.test_utils.ManualLaunch
import com.kylecorry.trail_sense.test_utils.TestData
import com.kylecorry.trail_sense.test_utils.TestUtils
import com.kylecorry.trail_sense.test_utils.TestUtils.clickListItemMenu
import com.kylecorry.trail_sense.test_utils.ToolTestBase
import com.kylecorry.trail_sense.tools.tides.domain.TideEstimator
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.Assume.assumeFalse
import org.junit.Test

class ToolTidesTest : ToolTestBase(Tools.TIDES, boston) {

    @Test
    fun canCreateAndViewATideTable() {
        hasText(string(R.string.navigation_nearby_category), waitForTime = GPS_WAIT_FOR_TIMEOUT)
        hasText(R.id.tool_header_value, Regex("-?\\d+\\.\\d ft"))
        hasText(R.id.tool_header_status, NEXT_TIDE_FROM_NOW)
        hasText(R.id.tool_header_note, ESTIMATED_NOW)
        isNotVisible(R.id.choose_tide_btn)
        canChangeTheTime()
        canUseTheTideTable()
        click(R.id.tide_source)

        hasText(R.id.tide_list_title, string(R.string.tides))
        hasText(string(R.string.navigation_nearby_category))
        hasText(string(R.string.tide_model_auto))

        canCreateTide()
        canViewTide()
        canOpenTideList()
    }

    @Test
    @ManualLaunch
    fun selectingATideNearNowKeepsItsTime() {
        assumeFalse(isStagingBuild)
        val now = ZonedDateTime.now().withSecond(0).withNano(0)
        val time = if (now.hour == 23) now.minusMinutes(2) else now.plusMinutes(2)
        relaunchTool {
            TestData.addTideSource("Boston", boston, listOf(Tide.high(time, 0.3048f)))
        }
        hasText(R.id.tide_source, "Boston")
        click(R.id.tide_table_btn)
        val label = time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))
        click(label, exact = true)
        hasText(R.id.tool_header_value, "1.0 ft")
        // WHY: The header doesn't handle taps, so this taps the water behind it
        click(R.id.tool_header_value)
        hasText(R.id.tool_header_note) { it.endsWith(label) }
        click(R.id.tool_header_action)
        hasText(R.id.tool_header_note, string(R.string.tide_estimated_now))
    }

    @Test
    @ManualLaunch
    fun canEditATideTable() {
        assumeFalse(isStagingBuild)
        relaunchTool {
            TestData.addTideSource(
                "Tide 1",
                Coordinate(42.0, -72.0),
                listOf(Tide(ZonedDateTime.now(), true, 0.3048f))
            )
        }
        click(R.id.tide_source)

        clickListItemMenu(string(R.string.edit))

        hasText(R.id.create_tide_title, string(R.string.tide))

        hasText(R.id.tide_name) { it.startsWith("Tide 1") }

        selectMethod(R.string.lunitidal_interval)
        isChecked(R.id.lunitidal_interval_automatic)

        click(R.id.toolbar_action_button)

        hasText(R.id.tide_list_title, string(R.string.tides))
        hasText("Tide 1")

        click("Tide 1")

        hasText(R.id.tide_source, "Tide 1")
    }

    @Test
    @ManualLaunch
    fun showsTheTidesOfASeededTideTable() {
        assumeFalse(isStagingBuild)
        // NOAA CO-OPS predictions, Boston (8443970), MLLW, metric, hilo, GMT
        val published = listOf(
            Triple("2024-06-20T02:14:00Z", true, 3.042f),
            Triple("2024-06-20T08:43:00Z", false, 0.206f),
            Triple("2024-06-20T14:54:00Z", true, 2.622f),
            Triple("2024-06-20T20:46:00Z", false, 0.493f),
            Triple("2024-06-21T02:57:00Z", true, 3.13f),
            Triple("2024-06-21T09:27:00Z", false, 0.103f),
            Triple("2024-06-21T15:39:00Z", true, 2.666f),
            Triple("2024-06-21T21:30:00Z", false, 0.435f),
            Triple("2024-06-22T03:40:00Z", true, 3.21f),
            Triple("2024-06-22T10:11:00Z", false, 0.013f),
            Triple("2024-06-22T16:24:00Z", true, 2.715f),
            Triple("2024-06-22T22:15:00Z", false, 0.376f)
        )
        relaunchTool {
            TestData.addTideSource(
                "Boston",
                boston,
                published.map { Tide(Instant.parse(it.first).atZone(ZoneOffset.UTC), it.second, it.third) }
            )
        }
        // The closest tide is shown by default
        hasText(R.id.tide_source, "Boston")
        click(R.id.date_btn)
        TestUtils.pickDate(2024, 6, 21)

        // The displayed day is in the device time zone
        val day = LocalDate.of(2024, 6, 21)
        val zone = ZoneId.systemDefault()
        val expected = published.filter { Instant.parse(it.first).atZone(zone).toLocalDate() == day }
        click(R.id.tide_table_btn)
        // WHY: Only the first day is on screen, and it is the selected day
        expected.forEach { (time, _, heightMeters) ->
            hasText(withinTwoMinutes(Instant.parse(time), zone), exact = true)
            val height = String.format(Locale.US, "%.1f", heightMeters * METERS_TO_FEET)
            hasText("$height • ${string(R.string.official_tide)}", exact = true)
        }

        val (time, _, heightMeters) = expected.first { (_, isHigh) -> isHigh }
        click(R.id.tide_table_time)
        hasText(R.id.tool_header_value, String.format(Locale.US, "%.1f ft", heightMeters * METERS_TO_FEET))
        hasText(R.id.tool_header_note, Regex(".* (${withinTwoMinutes(Instant.parse(time), zone).pattern})"))
    }

    @Test
    @ManualLaunch
    fun canChooseATideWhenThereAreNoTides() {
        assumeFalse(isStagingBuild)
        relaunchTool {
            TestData.addTideSource("Denver", denver, emptyList(), TideEstimator.Model(denver))
        }
        click(R.id.tide_source)
        click("Denver")

        hasText(R.id.tool_header_phrase, string(R.string.no_tides))
        click(R.id.choose_tide_btn)
        hasText(R.id.tide_list_title, string(R.string.tides))
    }

    private fun withinTwoMinutes(time: Instant, zone: ZoneId): Regex {
        // The app finds the extremes of the water level numerically
        val formatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
        val allowed = (-2L..2L).joinToString("|") {
            Regex.escape(formatter.format(time.plusSeconds(it * 60).atZone(zone)))
        }
        return Regex(allowed)
    }

    private fun canCreateTide() {
        click(R.id.add_btn)

        hasText(R.id.create_tide_title, string(R.string.tide))
        hasText(R.id.estimate_algorithm_spinner, string(R.string.tide_model_auto))

        click(R.id.toolbar_action_button)
        hasText(string(R.string.required_field_error))

        selectMethod(R.string.tide_clock)
        input(R.id.tide_name, "Tide 1")
        input(R.id.utm, "42, -72")
        isChecked(R.id.tide_frequency_semidiurnal)

        scrollToEnd(R.id.scroll_view)

        hasText(R.id.tide_type, string(R.string.high_tide_letter))
        click(R.id.tide_type)
        hasText(R.id.tide_type, string(R.string.low_tide_letter))
        click(R.id.tide_type)
        hasText(R.id.tide_type, string(R.string.high_tide_letter))

        click(R.id.tide_time, index = 1)
        clickOk()
        clickOk()

        hasText(R.id.tide_time, index = 1) { it.isNotBlank() }

        click(R.id.tide_height, index = 1)
        input(string(R.string.distance), "1.0")
        clickOk()

        hasText(R.id.tide_height, "1.00 ft", index = 1)

        click(R.id.add_tide_entry)

        hasText(R.id.tide_type, string(R.string.low_tide_letter), index = 1)
        click(R.id.delete, index = 1)

        isNotVisible(R.id.tide_type, index = 1)

        click(R.id.toolbar_action_button)

        hasText(R.id.tide_source, "Tide 1")
    }

    private fun selectMethod(method: Int) {
        click(R.id.estimate_algorithm_spinner)
        click(string(method))
        clickOk()
        hasText(R.id.estimate_algorithm_spinner, string(method))
    }

    private fun canChangeTheTime() {
        isNotVisible(R.id.tool_header_action)
        click(R.id.next_date)
        hasText(R.id.tide_list_date, string(R.string.tomorrow))
        hasText(R.id.tool_header_status, NEXT_TIDE)
        hasText(R.id.tool_header_note, Regex("${string(R.string.tomorrow)} .*"))

        click(R.id.tool_header_action)
        hasText(R.id.tide_list_date, string(R.string.today))
        hasText(R.id.tool_header_note, ESTIMATED_NOW)
        isNotVisible(R.id.tool_header_action)
    }

    private fun canUseTheTideTable() {
        click(R.id.tide_table_btn)
        hasText(R.id.tide_table_high, "${string(R.string.high_tide)}, ft")
        hasText(R.id.tide_table_low, "${string(R.string.low_tide)}, ft")
        hasText(R.id.tide_table_height, Regex("-?\\d+\\.\\d"))
        isNotVisible(R.id.tide_table_official_note)
        clickRightToolbarButton(R.id.tide_table_title)
        isNotVisible(R.id.tide_table_title)
    }

    private fun canViewTide() {
        // WHY: The height is only known at the time that was entered
        hasText(R.id.tool_header_phrase, Regex("${string(R.string.tide_rising)}|${string(R.string.tide_falling)}"))
        hasText(R.id.tool_header_status, NEXT_TIDE_FROM_NOW)
        hasText(R.id.tool_header_note, string(R.string.tide_estimated_now))
        hasText(R.id.tide_list_date, string(R.string.today))
        waitForUndoToClose()

        click(R.id.tide_table_btn)
        hasText(R.id.tide_table_high, string(R.string.high_tide))
        hasText(R.id.tide_table_official_note, string(R.string.tide_table_official_note))
        hasText(R.id.tide_table_height, "1.0 • ${string(R.string.official_tide)}")
        clickRightToolbarButton(R.id.tide_table_title)
        isNotVisible(R.id.tide_table_title)
    }

    // WHY: The undo message for the deleted tide covers the tide table button until it times out
    private fun waitForUndoToClose() {
        not(waitForTime = 15000) { hasText(string(R.string.tide_deleted)) }
    }

    private fun canOpenTideList() {
        click(R.id.tide_source)

        hasText(R.id.tide_list_title, string(R.string.tides))
        hasText("Tide 1")
        hasText("1 tide", exact = true)
    }

    companion object {
        private val boston = Coordinate(42.3539, -71.0503)
        private val denver = Coordinate(39.7392, -104.9903)
        private val NEXT_TIDE = Regex("(Rising, high|Falling, low) \\d+:\\d{2} [AP]M")
        private val NEXT_TIDE_FROM_NOW = Regex("(High|Low) in (\\d+h|\\d+m|\\d+h \\d+m), at \\d+:\\d{2} [AP]M")
        private val ESTIMATED_NOW = Regex("(Rising|Falling), estimated now")
        private const val METERS_TO_FEET = 3.28084f
    }
}

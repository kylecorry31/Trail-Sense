package com.kylecorry.trail_sense.tools.astronomy

import android.view.View
import androidx.test.uiautomator.Direction
import com.kylecorry.andromeda.sense.Sensors
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.CustomUiUtils.isDarkThemeOn
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.test_utils.AutomationLibrary
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.click
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickOk
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickQuickAction
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isNotVisible
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isTrue
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isVisible
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.longClick
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.not
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.scrollUntil
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.string
import com.kylecorry.trail_sense.test_utils.TestUtils
import com.kylecorry.trail_sense.test_utils.TestUtils.handleExactAlarmsDialog
import com.kylecorry.trail_sense.test_utils.TestUtils.waitFor
import com.kylecorry.trail_sense.test_utils.ToolTestBase
import com.kylecorry.trail_sense.test_utils.views.view
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolAstronomyTest : ToolTestBase(Tools.ASTRONOMY, location) {

    @Test
    fun showsTheSunAndMoonForToday() {
        hasText(R.id.tool_header_value, Regex("([0-9]+h)? ?([0-9]+m)?"))
        hasText(R.id.tool_header_status, Regex("Until (sunset|sunrise) at .*"))
        hasText(R.id.date_btn, string(R.string.today))
        isVisible(R.id.astronomy_sky)
        isVisible(R.id.astronomy_timeline)
        isNotVisible(R.id.astronomy_now_btn)
        isVisible(R.id.sun_row)
        isVisible(R.id.moon_row)
    }

    @Test
    fun showsTheSunAndMoonTimesForADate() {
        goToDate(2024, 6, 21)
        hasText(R.id.date_btn, "Fri, Jun 21, 2024")

        click(R.id.sun_row)
        hasText(R.id.astronomy_sheet_title, string(R.string.sun))
        hasTime("2024-06-21T09:12:00Z")
        hasTime("2024-06-22T00:27:00Z")
        scrollUntil { hasTime("2024-06-21T16:50:00Z") }
        click(R.id.astronomy_sheet_close)

        click(R.id.moon_row)
        hasText(R.id.astronomy_sheet_title, string(R.string.moon))
        hasTime("2024-06-21T08:15:00Z", toleranceMinutes = 3)
        hasTime("2024-06-22T00:47:00Z", toleranceMinutes = 3)
        scrollUntil {
            hasText(Regex(Regex.escape(string(R.string.full_moon)), RegexOption.IGNORE_CASE))
            hasText(Regex("(99|100)%"))
        }
    }

    @Test
    fun canToggleTheSunsetAndSunriseAlerts() {
        TestUtils.openQuickActions()
        clickQuickAction(Tools.QUICK_ACTION_SUNSET_ALERT)

        handleExactAlarmsDialog()

        clickQuickAction(Tools.QUICK_ACTION_SUNSET_ALERT)

        clickQuickAction(Tools.QUICK_ACTION_SUNRISE_ALERT)

        handleExactAlarmsDialog()

        clickQuickAction(Tools.QUICK_ACTION_SUNRISE_ALERT)

        TestUtils.closeQuickActions()
    }

    @Test
    fun canViewTheSunAndMoonIn3D() {
        if (Tools.isToolAvailable(TestUtils.context, Tools.AUGMENTED_REALITY)) {
            not {
                hasText(
                    string(R.string.sunset_alerts_background_location_disclaimer)
                )
            }
            isNotVisible(R.id.button_3d)
            click(R.id.sun_row)
            scrollUntil { click(R.id.button_3d) }

            clickOk()
            if (!Sensors.hasGyroscope(TestUtils.context)) {
                clickOk()
            }
            isVisible(R.id.ar_view)
            hasText(R.id.ar_guide_name, string(R.string.sun))
        } else {
            click(R.id.sun_row)
            isVisible(R.id.astronomy_details)
            isNotVisible(R.id.button_3d)
        }
    }

    @Test
    fun verifyNightMode() {
        TestUtils.openQuickActions()
        clickQuickAction(Tools.QUICK_ACTION_NIGHT_MODE)

        if (AutomationLibrary.packageName == null) {
            waitFor {
                scenario.onActivity {
                    assertTrue(it.isDarkThemeOn())
                }
            }
        }

        TestUtils.openQuickActions()
        clickQuickAction(Tools.QUICK_ACTION_NIGHT_MODE)
    }

    @Test
    fun canMoveBetweenDates() {
        hasText(R.id.date_btn, string(R.string.today))

        click(R.id.next_date)
        hasText(R.id.date_btn, string(R.string.tomorrow))

        click(R.id.prev_date)
        click(R.id.prev_date)
        hasText(R.id.date_btn, string(R.string.yesterday))

        longClick(R.id.date_btn)
        hasText(R.id.date_btn, string(R.string.today))
    }

    @Test
    fun canFindTheNextFullMoonAndNewMoon() {
        goToDate(2025, 3, 1)

        findNext("Full Moon")
        hasText(R.id.date_btn, Regex("\\w{3}, Mar 1[345], 2025"), waitForTime = SEARCH_TIMEOUT)

        findNext("New Moon")
        hasText(R.id.date_btn, Regex("\\w{3}, Mar (28|29|30), 2025"), waitForTime = SEARCH_TIMEOUT)
    }

    @Test
    fun canViewAMeteorShower() {
        goToDate(2025, 8, 1)

        findNext("Meteor Shower")
        hasText(R.id.date_btn, Regex("August 1[123], 2025"), waitForTime = SEARCH_TIMEOUT)
        scrollUntil { click(string(R.string.meteor_shower)) }

        hasText(R.id.astronomy_sheet_title, string(R.string.meteor_shower))
        scrollUntil { hasText("Perseids") }

        click(R.id.astronomy_sheet_close)
        isVisible(R.id.sun_row)
    }

    @Test
    fun showsTheDateOfAMeteorShowerThatPeaksTheNextDay() {
        goToDate(2025, 8, 1)
        findNext("Meteor Shower")
        hasText(R.id.date_btn, Regex("August 1[123], 2025"), waitForTime = SEARCH_TIMEOUT)
        scrollUntil { hasText(Regex("Peak at .*")) }
        not { hasText(Regex("Peak at .* Aug .*")) }

        click(R.id.prev_date)

        scrollUntil { hasText(Regex("Peak at .* Aug 1[123], 2025.*")) }
    }

    @Test
    fun showsTheSkyWhenTheManualLocationIsNotSet() {
        relaunchTool { TestUtils.setLocationOverride(Coordinate.zero) }

        isVisible(R.id.astronomy_sky)
        isVisible(R.id.sun_row)
        hasText(string(R.string.location_not_set))
        isTrue { getHeaderTopPadding() == 0 }

        click(R.id.error_close)
        isTrue { getHeaderTopPadding() > 0 }
    }

    @Test
    fun hidesTheMoonPeakWhenThereIsNotOne() {
        goToDate(2027, 1, 23)
        click(R.id.moon_row)
        scrollUntil { hasText(string(R.string.peak_time)) }
        click(R.id.astronomy_sheet_close)

        click(R.id.prev_date)
        click(R.id.moon_row)
        hasText(R.id.astronomy_sheet_title, string(R.string.moon))
        scrollUntil { hasText(string(R.string.supermoon)) }
        not { hasText(string(R.string.peak_time)) }
    }

    @Test
    fun hidesTheNowButtonWhenReturningToTheSky() {
        if (!Tools.isToolAvailable(TestUtils.context, Tools.AUGMENTED_REALITY)) {
            return
        }
        waitFor {
            view(R.id.astronomy_sky).uiObject.swipe(Direction.LEFT, 0.5f)
        }
        isVisible(R.id.astronomy_now_btn)

        click(R.id.sun_row)
        scrollUntil { click(R.id.button_3d) }
        clickOk()
        if (!Sensors.hasGyroscope(TestUtils.context)) {
            clickOk()
        }
        isVisible(R.id.ar_view)
        TestUtils.back()

        isVisible(R.id.astronomy_sky)
        isNotVisible(R.id.astronomy_now_btn)
    }

    @Test
    fun canChangeTheTimeAndGoBackToNow() {
        dragToAnotherTime(R.id.astronomy_timeline)
    }

    @Test
    fun canChangeTheTimeInTheTimeView() {
        relaunchTool {
            PreferencesSubsystem.getInstance(TestUtils.context).preferences
                .putString(string(R.string.pref_astronomy_view_mode), "time")
        }

        isVisible(R.id.astronomy_chart)
        isNotVisible(R.id.astronomy_sky)
        isVisible(R.id.astronomy_timeline)
        dragToAnotherTime(R.id.astronomy_chart)
    }

    private fun dragToAnotherTime(id: Int) {
        isNotVisible(R.id.astronomy_now_btn)
        waitFor {
            view(id).uiObject.swipe(Direction.LEFT, 0.5f)
        }
        hasText(R.id.tool_header_status, Regex("(Today|Tomorrow|Yesterday) at .*"))
        isVisible(R.id.tool_header_phrase)

        click(R.id.astronomy_now_btn)
        hasText(R.id.tool_header_status, Regex("Until (sunset|sunrise) at .*"))
        isNotVisible(R.id.astronomy_now_btn)
    }

    private fun getHeaderTopPadding(): Int {
        var padding = -1
        scenario.onActivity { padding = it.findViewById<View>(R.id.astronomy_header).paddingTop }
        return padding
    }

    private fun goToDate(year: Int, month: Int, day: Int) {
        click(R.id.date_btn)
        TestUtils.pickDate(year, month, day)
    }

    private fun findNext(event: String) {
        click(R.id.search_btn)
        click(event, exact = true)
        clickOk()
    }

    private fun hasTime(utc: String, toleranceMinutes: Long = 2) {
        // WHY: The app's sun and moon models can differ from the published times by a few minutes
        val formatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
        val time = Instant.parse(utc)
        val allowed = (-toleranceMinutes..toleranceMinutes).joinToString("|") {
            Regex.escape(formatter.format(time.plusSeconds(it * 60).atZone(ZoneId.systemDefault())))
        }
        hasText(Regex(allowed))
    }

    companion object {
        private val location = Coordinate(42.03, -71.97)
        private const val SEARCH_TIMEOUT = 30000L
    }
}

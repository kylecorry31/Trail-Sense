package com.kylecorry.trail_sense.tools.weather

import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.test_utils.AutomationLibrary
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.click
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickOk
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickQuickAction
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.doesNotHaveNotification
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.doesNotHaveText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasNotification
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isChecked
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isNotChecked
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isVisible
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.not
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.optional
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.scrollUntil
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.string
import com.kylecorry.trail_sense.test_utils.ManualLaunch
import com.kylecorry.trail_sense.test_utils.TestData
import com.kylecorry.trail_sense.test_utils.TestUtils
import com.kylecorry.trail_sense.test_utils.TestUtils.context
import com.kylecorry.trail_sense.test_utils.TestUtils.waitFor
import com.kylecorry.trail_sense.test_utils.ToolTestBase
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.weather.infrastructure.WeatherMonitorService
import java.time.Duration
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import org.junit.Test

class ToolWeatherTest : ToolTestBase(Tools.WEATHER) {

    @Test
    fun showsTheWeatherFromTheDevicesSensors() {
        assumeTrue(Tools.isToolAvailable(context, Tools.WEATHER))

        not(waitForTime = AutomationLibrary.GPS_WAIT_FOR_TIMEOUT) {
            hasText("Updating weather")
        }

        hasText(R.id.forecast_empty, string(R.string.weather_no_forecast))

        scrollUntil { isVisible(R.id.pressure_card) }
        waitFor(15000) {
            hasText(R.id.pressure_card, Regex("\\d+(\\.\\d+)? in"))
        }
        isVisible(R.id.chart)
        isChecked(R.id.pressure_card)

        click(R.id.temperature_card)
        isChecked(R.id.temperature_card)
        isNotChecked(R.id.pressure_card)
        hasText(R.id.temperature_card, Regex("\\d+(\\.\\d+)? °F"))
        hasText(R.id.reading_description, Regex("Typical \\d+(\\.\\d+)? °F to \\d+(\\.\\d+)? °F"))
        click(R.id.reading_link)
        hasText(string(R.string.next_24_hours))
        clickOk()

        click(R.id.history_duration)
        click("12h")
        hasText(R.id.history_duration, "Last 12h")

        scrollUntil { hasText(R.id.forecast_footer, Regex("Updated .+ ago")) }
    }

    @Test
    fun canUseWeatherMonitor() {
        assumeTrue(Tools.isToolAvailable(context, Tools.WEATHER))

        hasText(R.id.play_bar_title, "Off - 30min")
        click(R.id.play_btn)

        if (AutomationLibrary.packageName == null) {
            hasNotification(
                WeatherMonitorService.WEATHER_NOTIFICATION_ID,
                title = string(R.string.weather)
            )
        }

        optional {
            hasText(string(R.string.battery_settings_limit_accuracy))
            doesNotHaveText(string(R.string.battery_settings_limit_accuracy))
        }

        hasText(R.id.play_bar_title, "On - 30min")

        click(R.id.play_btn)

        if (AutomationLibrary.packageName == null) {
            doesNotHaveNotification(WeatherMonitorService.WEATHER_NOTIFICATION_ID)
        }
    }

    @Test
    fun canUseWeatherMonitorFromTheQuickAction() {
        assumeTrue(Tools.isToolAvailable(context, Tools.WEATHER))

        TestUtils.openQuickActions()
        clickQuickAction(Tools.QUICK_ACTION_WEATHER_MONITOR)

        if (AutomationLibrary.packageName == null) {
            hasNotification(
                WeatherMonitorService.WEATHER_NOTIFICATION_ID,
                title = string(R.string.weather)
            )
        }

        optional {
            hasText(string(R.string.battery_settings_limit_accuracy))
            doesNotHaveText(string(R.string.battery_settings_limit_accuracy))
        }

        clickQuickAction(Tools.QUICK_ACTION_WEATHER_MONITOR)

        if (AutomationLibrary.packageName == null) {
            doesNotHaveNotification(WeatherMonitorService.WEATHER_NOTIFICATION_ID)
        }

        TestUtils.closeQuickActions()
    }

    // Seeds known pressure histories and verifies the forecast shown to the user, covering the whole
    // pipeline from stored readings to the weather screen.

    @Test
    @ManualLaunch
    fun fallingPressureShowsTheThreeHourDrop() {
        openWithPressureTrend(1018f, 1012f, Duration.ofHours(6))

        // 6 hPa lost over 6 hours is a 3 hPa drop every 3 hours
        hasTendency(-3f)
        scrollUntil { hasText("1012.0 hPa", exact = true) }
        scrollUntil { isVisible(R.id.chart) }
        doesNotHaveText(string(R.string.weather_storm), waitForTime = 0)
    }

    @Test
    @ManualLaunch
    fun rapidlyFallingPressureShowsAStormAlert() {
        openWithPressureTrend(1020f, 1010f, Duration.ofHours(3))

        hasText(R.id.forecast_period_time) { it.startsWith(string(R.string.now)) }
        hasText(R.id.forecast_period_chance, Regex("\\d+% (rain|snow)"))
        click(R.id.forecast_period_time)
        hasText(Regex("Rain|Snow"))
        clickOk()
        hasText(R.id.forecast_alerts, string(R.string.weather_storm))
        click(R.id.alert_title)
        hasText(string(R.string.weather_alert_storm_description))
        clickOk()

        hasTendency(-10f)
        scrollUntil { hasText("1010.0 hPa", exact = true) }
    }

    @Test
    @ManualLaunch
    fun readingsSpanningUnderTenMinutesAreNotUsedToForecast() {
        // The same large drop, but in too short a period to be trusted
        openWithPressureTrend(
            1020f,
            1010f,
            Duration.ofMinutes(5),
            interval = Duration.ofMinutes(1)
        )

        hasText(R.id.forecast_empty, string(R.string.weather_no_forecast))
        doesNotHaveText(string(R.string.weather_storm), waitForTime = 0)
    }

    @Test
    @ManualLaunch
    fun pressureIsConvertedToTheSelectedUnits() {
        openWithPressureTrend(1013.25f, 1013.25f, Duration.ofHours(6), units = "in")

        scrollUntil { hasText(Regex("29\\.92 in")) }
    }

    // WHY: The forecast removes the daily pressure tide, which shifts the tendency by up to about 0.2 hPa at Tromsø depending on the time of day
    private fun hasTendency(hpa: Float) {
        val accepted = (-TENDENCY_TOLERANCE_HUNDREDTHS..TENDENCY_TOLERANCE_HUNDREDTHS).map { "%.2f hPa / 3h".format(hpa + it / 100f) }.distinct()
        scrollUntil { hasText(R.id.reading_description, Regex(".*(${accepted.joinToString("|") { Regex.escape(it) }})")) }
    }

    private fun setPressureUnits(units: String) {
        PreferencesSubsystem.getInstance(TestUtils.context).preferences.putString(
            string(R.string.pref_pressure_units),
            units
        )
    }

    private fun openWithPressureTrend(
        start: Float,
        end: Float,
        duration: Duration,
        interval: Duration = Duration.ofMinutes(15),
        units: String = "hpa"
    ) {
        assumeFalse(isStagingBuild)
        assumeTrue(Tools.isToolAvailable(TestUtils.context, Tools.WEATHER))
        setPressureUnits(units)
        relaunchTool {
            TestData.addPressureTrend(start, end, duration, interval = interval, location = TROMSO)
        }
    }

    companion object {
        // WHY: The daily pressure tide is strongest at the equator and much weaker near the poles, so the tendency barely depends on the time of day
        private val TROMSO = Coordinate(69.65, 18.96)
        private const val TENDENCY_TOLERANCE_HUNDREDTHS = 25
    }
}

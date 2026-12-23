package com.kylecorry.trail_sense.tools.battery

import android.os.SystemClock
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.automations.Automation
import com.kylecorry.trail_sense.shared.automations.AutomationRepo
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.OPTIONAL_WAIT_FOR_TIMEOUT
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.backUntil
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.click
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickRightToolbarButton
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.doesNotHaveText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isChecked
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isNotChecked
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isVisible
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.optional
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.scrollUntil
import com.kylecorry.trail_sense.test_utils.ManualLaunch
import com.kylecorry.trail_sense.test_utils.TestUtils.context
import com.kylecorry.trail_sense.test_utils.TestUtils.waitFor
import com.kylecorry.trail_sense.test_utils.ToolTestBase
import com.kylecorry.trail_sense.test_utils.notifications.hasTitle
import com.kylecorry.trail_sense.test_utils.notifications.notification
import com.kylecorry.trail_sense.test_utils.views.ListItem
import com.kylecorry.trail_sense.tools.battery.domain.BatteryReading
import com.kylecorry.trail_sense.tools.battery.infrastructure.persistence.BatteryRepo
import com.kylecorry.trail_sense.tools.paths.PathsToolRegistration
import com.kylecorry.trail_sense.tools.paths.infrastructure.alerts.BacktrackAlerter
import com.kylecorry.trail_sense.tools.pedometer.PedometerToolRegistration
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.weather.WeatherToolRegistration
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Test

class ToolBatteryTest : ToolTestBase(Tools.BATTERY) {

    // The device was awake for 15 of the last 60 minutes
    override fun seedData() = runBlocking {
        val elapsed = Duration.ofHours(1)
        BatteryRepo.getInstance(context).add(
            BatteryReading(
                Instant.now().minus(elapsed),
                100f,
                0f,
                false,
                Duration.ofMillis(SystemClock.uptimeMillis()).minusMinutes(15),
                Duration.ofMillis(SystemClock.elapsedRealtime()).minus(elapsed)
            )
        )
    }

    @Test
    fun showsTheBatteryChargeAndTheBatteryLog() {
        // The charge comes from the emulator's battery, so only the format is checked
        hasText(Regex("\\d+%"))
        hasText(Regex("(Charging|Discharging).*"))
        hasText("Battery log")
        hasText("Updates every 1h - Low battery usage")
    }

    @Test
    fun showsTheDeepSleepFromTheBatteryLog() {
        assumeFalse(isStagingBuild)

        // The device stays awake while the test runs, so the percent drops slightly below 75%
        hasText(R.id.battery_deep_sleep, Regex("Deep sleep: 7[45]% \\(last 1h\\)"))
    }

    @Test
    fun canTurnOnLowPowerModeAndStopTheBatteryLog() {
        isNotChecked(R.id.low_power_mode_switch)
        click(R.id.low_power_mode_switch)
        isChecked(R.id.low_power_mode_switch)

        click(ListItem.trailingIconButton)
        doesNotHaveText("Battery log")
    }

    @Test
    @ManualLaunch
    fun hasBuiltInAutomations() = runBlocking {
        val repo = getAppService<AutomationRepo>()
        val prefs = PreferencesSubsystem.getInstance(context).preferences
        val weather = context.getString(R.string.pref_low_power_mode_weather)
        val backtrack = context.getString(R.string.pref_low_power_mode_backtrack)
        val enabled = BatteryToolRegistration.BROADCAST_POWER_SAVING_MODE_ENABLED
        val disabled = BatteryToolRegistration.BROADCAST_POWER_SAVING_MODE_DISABLED
        val pauseWeather = Automation(enabled, WeatherToolRegistration.ACTION_PAUSE_WEATHER_MONITOR)
        val pauseBacktrack = Automation(enabled, PathsToolRegistration.ACTION_PAUSE_BACKTRACK)
        val alwaysEnabled = setOf(
            Automation(enabled, PedometerToolRegistration.ACTION_PAUSE_PEDOMETER),
            Automation(disabled, WeatherToolRegistration.ACTION_RESUME_WEATHER_MONITOR),
            Automation(disabled, PathsToolRegistration.ACTION_RESUME_BACKTRACK),
            Automation(disabled, PedometerToolRegistration.ACTION_RESUME_PEDOMETER)
        )
        try {
            prefs.putBoolean(weather, false)
            prefs.putBoolean(backtrack, false)
            assertEquals(alwaysEnabled, repo.getAll().first())
            prefs.putBoolean(backtrack, true)
            assertEquals(alwaysEnabled + pauseBacktrack, repo.getAll().first())
            prefs.putBoolean(weather, true)
            assertEquals(alwaysEnabled + pauseWeather + pauseBacktrack, repo.getAll().first())
            prefs.putBoolean(backtrack, false)
            assertEquals(alwaysEnabled + pauseWeather, repo.getAll().first())
        } finally {
            prefs.remove(weather)
            prefs.remove(backtrack)
        }
    }

    @Test
    fun showsTheSystemBatteryTipsAndOpensTheBatterySettings() {
        scrollUntil {
            click("Airplane mode")
        }
        optional(OPTIONAL_WAIT_FOR_TIMEOUT) {
            hasText("Network")
        }
        backUntil { isVisible(R.id.battery_title) }

        hasListItems("Airplane mode", "Other tips")

        clickRightToolbarButton(R.id.battery_title)
        hasText("Battery")
    }

    private fun hasListItems(vararg items: String) {
        for (item in items) {
            scrollUntil(maxScrolls = 30, amountPerScroll = 0.8f) {
                hasText(item)
            }
        }
    }
}

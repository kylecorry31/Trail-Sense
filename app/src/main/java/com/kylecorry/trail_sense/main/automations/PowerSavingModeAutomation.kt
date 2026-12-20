package com.kylecorry.trail_sense.main.automations

import android.content.Context
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.automations.Automation
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.tools.battery.BatteryToolRegistration
import com.kylecorry.trail_sense.tools.paths.PathsToolRegistration
import com.kylecorry.trail_sense.tools.pedometer.PedometerToolRegistration
import com.kylecorry.trail_sense.tools.weather.WeatherToolRegistration
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

object PowerSavingModeAutomation {

    fun getAll(context: Context): Flow<Set<Automation>> = callbackFlow {
        val prefs = getAppService<UserPreferences>()
        val changeKeys = setOf(
            context.getString(R.string.pref_low_power_mode_weather),
            context.getString(R.string.pref_low_power_mode_backtrack)
        )

        fun currentRules() = rules(prefs.lowPowerModeDisablesWeather, prefs.lowPowerModeDisablesBacktrack)

        val changes = getAppService<PreferencesSubsystem>().preferences.onChange
        val listener: (String) -> Boolean = { key ->
            if (key in changeKeys) {
                trySend(currentRules())
            }
            true
        }
        changes.subscribe(listener)
        trySend(currentRules())
        awaitClose { changes.unsubscribe(listener) }
    }.conflate()

    private fun rules(pauseWeather: Boolean, pauseBacktrack: Boolean) = buildSet {
        val enabled = BatteryToolRegistration.BROADCAST_POWER_SAVING_MODE_ENABLED
        val disabled = BatteryToolRegistration.BROADCAST_POWER_SAVING_MODE_DISABLED
        if (pauseWeather) {
            add(Automation(enabled, WeatherToolRegistration.ACTION_PAUSE_WEATHER_MONITOR))
        }
        if (pauseBacktrack) {
            add(Automation(enabled, PathsToolRegistration.ACTION_PAUSE_BACKTRACK))
        }
        add(Automation(enabled, PedometerToolRegistration.ACTION_PAUSE_PEDOMETER))
        add(Automation(disabled, WeatherToolRegistration.ACTION_RESUME_WEATHER_MONITOR))
        add(Automation(disabled, PathsToolRegistration.ACTION_RESUME_BACKTRACK))
        add(Automation(disabled, PedometerToolRegistration.ACTION_RESUME_PEDOMETER))
    }
}

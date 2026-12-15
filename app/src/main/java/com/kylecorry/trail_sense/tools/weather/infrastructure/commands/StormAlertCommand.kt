package com.kylecorry.trail_sense.tools.weather.infrastructure.commands

import android.content.Context
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.alerts.IDismissibleValueAlerter
import com.kylecorry.trail_sense.shared.commands.generic.Command
import com.kylecorry.trail_sense.shared.preferences.Flag
import com.kylecorry.trail_sense.shared.preferences.PreferencesFlag
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherAlertType
import com.kylecorry.trail_sense.tools.weather.infrastructure.IWeatherPreferences
import com.kylecorry.trail_sense.tools.weather.infrastructure.alerts.StormAlerter

class StormAlertCommand(
    private val justShownFlag: Flag,
    private val prefs: IWeatherPreferences,
    private val alerter: IDismissibleValueAlerter<WeatherForecast>
) : Command<WeatherForecast> {

    override fun execute(value: WeatherForecast) {
        val sentAlert = justShownFlag.get()

        if (value.alerts.any { it.type == WeatherAlertType.Storm }) {
            val shouldSend = prefs.sendStormAlerts && prefs.shouldMonitorWeather
            if (shouldSend && !sentAlert) {
                alerter.alert(value)
                justShownFlag.set(true)
            }
        } else {
            alerter.dismiss()
            justShownFlag.set(false)
        }
    }

    companion object {
        fun create(context: Context): StormAlertCommand {
            val prefs = PreferencesSubsystem.getInstance(context).preferences
            return StormAlertCommand(
                PreferencesFlag(prefs, context.getString(R.string.pref_just_sent_alert)),
                UserPreferences(context).weather,
                StormAlerter(context)
            )
        }

    }

}

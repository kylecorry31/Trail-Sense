package com.kylecorry.trail_sense.tools.weather.infrastructure.commands

import android.content.Context
import com.kylecorry.andromeda.core.time.IZonedDateTimeProvider
import com.kylecorry.andromeda.core.time.SystemZonedDateTimeProvider
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.alerts.IValueAlerter
import com.kylecorry.trail_sense.shared.commands.generic.Command
import com.kylecorry.trail_sense.tools.weather.domain.CanSendDailyForecast
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast
import com.kylecorry.trail_sense.tools.weather.infrastructure.IWeatherPreferences
import com.kylecorry.trail_sense.tools.weather.infrastructure.alerts.DailyWeatherAlerter

class DailyWeatherAlertCommand(
    private val prefs: IWeatherPreferences,
    private val alerter: IValueAlerter<WeatherForecast>,
    private val timeProvider: IZonedDateTimeProvider
) : Command<WeatherForecast> {

    override fun execute(value: WeatherForecast) {
        if (!prefs.shouldShowDailyWeatherNotification || !prefs.shouldMonitorWeather) {
            return
        }

        val time = timeProvider.getTime()

        val scheduled = prefs.dailyForecastTime
        if (!CanSendDailyForecast(scheduled).isSatisfiedBy(time.toLocalTime())) {
            return
        }

        val date = if (time.toLocalTime() < scheduled) time.toLocalDate().minusDays(1) else time.toLocalDate()
        if (date == prefs.dailyWeatherLastSent) {
            return
        }

        prefs.dailyWeatherLastSent = date
        alerter.alert(value)
    }

    companion object {
        fun create(context: Context): DailyWeatherAlertCommand {
            val prefs = UserPreferences(context).weather
            return DailyWeatherAlertCommand(
                prefs,
                DailyWeatherAlerter(context, FormatService.getInstance(context), prefs),
                SystemZonedDateTimeProvider()
            )
        }
    }
}

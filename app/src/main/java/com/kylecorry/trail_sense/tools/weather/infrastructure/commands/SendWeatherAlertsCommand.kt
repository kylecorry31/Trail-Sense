package com.kylecorry.trail_sense.tools.weather.infrastructure.commands

import android.content.Context
import com.kylecorry.trail_sense.shared.commands.generic.Command
import com.kylecorry.trail_sense.shared.commands.generic.ComposedCommand
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast

class SendWeatherAlertsCommand(private val context: Context) : Command<WeatherForecast> {

    override fun execute(value: WeatherForecast) {
        val command = ComposedCommand(
            DailyWeatherAlertCommand.create(context),
            StormAlertCommand.create(context),
            CurrentWeatherAlertCommand.create(context)
        )
        command.execute(value)
    }

}

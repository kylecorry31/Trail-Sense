package com.kylecorry.trail_sense.tools.weather.infrastructure.alerts

import android.content.Context
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.notify.Notify
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.alerts.IValueAlerter
import com.kylecorry.trail_sense.shared.alerts.NotificationSubsystem
import com.kylecorry.trail_sense.shared.navigation.NavigationUtils
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast
import com.kylecorry.trail_sense.tools.weather.infrastructure.IWeatherPreferences
import com.kylecorry.trail_sense.tools.weather.ui.WeatherFormatService

class DailyWeatherAlerter(
    private val context: Context,
    private val formatter: FormatService,
    private val prefs: IWeatherPreferences
) : IValueAlerter<WeatherForecast> {

    private val weatherFormatter = WeatherFormatService(context)
    override fun alert(value: WeatherForecast) {
        val today = value.periods.firstOrNull()
        val period = if (prefs.dailyWeatherIsForTonight) {
            value.periods.lastOrNull()?.takeIf { it.primaryCondition != null } ?: today
        } else {
            today
        }
        val forecast = period?.primaryCondition
        val icon = weatherFormatter.getWeatherImage(forecast?.condition)
        val name = weatherFormatter.formatPrimaryWeather(period)
        val likelihood = weatherFormatter.formatLikelihood(forecast?.likelihood).lowercase()
        val condition = if (likelihood.isEmpty()) name else "$name $likelihood"

        val low = value.dailyTemperatureRange?.start
        val high = value.dailyTemperatureRange?.end

        val temperatureStr = if (high != null && low != null) {
            val units = UserPreferences(context).temperatureUnits
            val lowValue = formatter.formatTemperature(
                low.convertTo(units)
            )
            val highValue = formatter.formatTemperature(
                high.convertTo(units)
            )
            context.getString(R.string.slash_separated_pair, highValue, lowValue)
        } else {
            null
        }

        val description = if (temperatureStr != null) {
            context.getString(R.string.dot_separated_pair, temperatureStr, condition)
        } else {
            condition
        }

        val openIntent = NavigationUtils.pendingIntent(context, R.id.action_weather)

        val notification = Notify.status(
            context,
            DAILY_CHANNEL_ID,
            context.getString(if (prefs.dailyWeatherIsForTonight) R.string.tonights_forecast else R.string.todays_forecast),
            description,
            icon,
            showBigIcon = prefs.showColoredNotificationIcon,
            group = NOTIFICATION_GROUP_DAILY_WEATHER,
            intent = openIntent,
            autoCancel = true
        )

        DependencyRegistry.get<NotificationSubsystem>().send(DAILY_NOTIFICATION_ID, notification)
    }

    companion object {
        private const val DAILY_NOTIFICATION_ID = 798643
        const val DAILY_CHANNEL_ID = "daily-weather"
        private const val NOTIFICATION_GROUP_DAILY_WEATHER = "trail_sense_daily_weather"
    }
}

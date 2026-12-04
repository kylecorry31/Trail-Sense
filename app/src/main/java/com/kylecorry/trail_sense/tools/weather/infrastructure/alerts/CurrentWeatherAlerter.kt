package com.kylecorry.trail_sense.tools.weather.infrastructure.alerts

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.kylecorry.andromeda.notify.Notify
import com.kylecorry.sol.science.meteorology.PressureTendency
import com.kylecorry.sol.units.Pressure
import com.kylecorry.sol.units.PressureUnits
import com.kylecorry.sol.units.TemperatureUnits
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.Units
import com.kylecorry.trail_sense.shared.alerts.IValueAlerter
import com.kylecorry.trail_sense.shared.navigation.NavigationUtils
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast
import com.kylecorry.trail_sense.tools.weather.infrastructure.IWeatherPreferences
import com.kylecorry.trail_sense.tools.weather.infrastructure.WeatherMonitorService
import com.kylecorry.trail_sense.tools.weather.infrastructure.receivers.WeatherStopMonitoringReceiver
import com.kylecorry.trail_sense.tools.weather.ui.WeatherFormatService

class CurrentWeatherAlerter(
    private val context: Context,
    private val formatter: FormatService,
    private val pressureUnits: PressureUnits,
    private val temperatureUnits: TemperatureUnits,
    private val prefs: IWeatherPreferences
) : IValueAlerter<WeatherForecast> {

    private val weatherFormatter = WeatherFormatService(context)

    override fun alert(value: WeatherForecast) {
        val period = value.periods.firstOrNull()
        val primary = period?.primaryCondition
        val tendency = value.current.pressureTendency
        val lastPressure = value.current.observation?.pressureReading()?.value?.convertTo(pressureUnits)
        val lastTemperature = value.current.observation?.temperature?.convertTo(temperatureUnits)
        val icon = weatherFormatter.getWeatherImage(primary?.condition)
        val weather = weatherFormatter.formatWeather(primary?.condition)
        val arrival = period?.let {
            weatherFormatter.formatLikelihoodAndArrival(primary?.likelihood, value.issuedAt, it).lowercase()
        }.orEmpty()
        val secondary = period?.secondaryCondition
            ?.takeUnless { it.condition.isSky }
            ?.let { weatherFormatter.formatForecastCondition(it, value.issuedAt, period).lowercase() }

        val descriptionStringBuilder = StringBuilder()
        descriptionStringBuilder.append(weather)

        if (secondary != null) {
            descriptionStringBuilder.append(", $secondary")
        } else if (arrival.isNotEmpty()) {
            descriptionStringBuilder.append(" $arrival")
        }

        if (prefs.shouldShowTemperatureInNotification && lastTemperature != null) {
            descriptionStringBuilder.append(" ${context.getString(R.string.dot)} ")
            descriptionStringBuilder.append(formatter.formatTemperature(lastTemperature))
        }

        if (prefs.shouldShowPressureInNotification && lastPressure != null) {
            descriptionStringBuilder.append(" ${context.getString(R.string.dot)} ")
            descriptionStringBuilder.append(
                formatter.formatPressure(lastPressure, Units.getDecimalPlaces(pressureUnits))
            )
            descriptionStringBuilder.append(" (${getTendencyString(tendency, pressureUnits)})")
        }

        val newNotification = getNotification(
            descriptionStringBuilder.toString(),
            icon
        )
        updateNotificationText(newNotification)
    }

    private fun getNotification(text: String, icon: Int): Notification {
        val stopIntent = Intent(context, WeatherStopMonitoringReceiver::class.java)
        val openIntent = NavigationUtils.pendingIntent(context, R.id.action_weather)

        val stopPendingIntent: PendingIntent =
            PendingIntent.getBroadcast(context, 0, stopIntent, PendingIntent.FLAG_IMMUTABLE)

        val stopAction = Notify.action(
            context.getString(R.string.stop),
            stopPendingIntent,
            R.drawable.ic_cancel
        )

        val title = context.getString(R.string.weather)

        return Notify.persistent(
            context,
            WEATHER_CHANNEL_ID,
            title,
            text,
            icon,
            showBigIcon = prefs.showColoredNotificationIcon,
            group = NOTIFICATION_GROUP_WEATHER,
            intent = openIntent,
            actions = listOf(stopAction)
        )
    }

    private fun getTendencyString(
        tendency: PressureTendency,
        units: PressureUnits
    ): String {
        val pressure = Pressure.hpa(tendency.amount).convertTo(units)
        val formatted = formatter.formatPressure(
            pressure,
            Units.getDecimalPlaces(units) + 1
        )
        return context.getString(R.string.pressure_tendency_format_2, formatted)
    }

    private fun updateNotificationText(notification: Notification) {
        Notify.update(context, WeatherMonitorService.WEATHER_NOTIFICATION_ID, notification)
    }

    companion object {
        const val WEATHER_CHANNEL_ID = "Weather"
        private const val NOTIFICATION_GROUP_WEATHER = "trail_sense_weather"

        fun getDefaultNotification(context: Context): Notification {
            val stopIntent = Intent(context, WeatherStopMonitoringReceiver::class.java)
            val openIntent = NavigationUtils.pendingIntent(context, R.id.action_weather)

            val stopPendingIntent: PendingIntent =
                PendingIntent.getBroadcast(context, 0, stopIntent, PendingIntent.FLAG_IMMUTABLE)

            val stopAction = Notify.action(
                context.getString(R.string.stop),
                stopPendingIntent,
                R.drawable.ic_cancel
            )

            val title = context.getString(R.string.weather)
            val subtitle = context.getString(R.string.updating_weather)

            return Notify.persistent(
                context,
                WEATHER_CHANNEL_ID,
                title,
                subtitle,
                R.drawable.cloud,
                group = NOTIFICATION_GROUP_WEATHER,
                intent = openIntent,
                actions = listOf(stopAction),
                showForegroundImmediate = true
            )
        }
    }
}

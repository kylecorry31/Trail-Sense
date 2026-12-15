package com.kylecorry.trail_sense.tools.weather.infrastructure.alerts

import android.content.Context
import androidx.core.app.NotificationCompat
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.notify.Notify
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.alerts.IDismissibleValueAlerter
import com.kylecorry.trail_sense.shared.alerts.NotificationSubsystem
import com.kylecorry.trail_sense.shared.logging.Logger
import com.kylecorry.trail_sense.shared.navigation.NavigationUtils
import com.kylecorry.trail_sense.tools.weather.WeatherToolRegistration
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast
import com.kylecorry.trail_sense.tools.weather.ui.WeatherFormatService

class StormAlerter(private val context: Context) : IDismissibleValueAlerter<WeatherForecast> {

    override fun alert(value: WeatherForecast) {
        val prefs = DependencyRegistry.get<UserPreferences>()
        val useAlarm = prefs.weather.useAlarmForStormAlert
        val notificationChannel = if (useAlarm) {
            WeatherToolRegistration.NOTIFICATION_CHANNEL_STORM_ALARM
        } else {
            WeatherToolRegistration.NOTIFICATION_CHANNEL_STORM_ALERT
        }
        val notification = Notify.alert(
            context,
            notificationChannel,
            context.getString(R.string.notification_storm_alert_title),
            WeatherFormatService(context).formatStormAlert(value),
            R.drawable.ic_alert,
            group = NOTIFICATION_GROUP_STORM,
            intent = NavigationUtils.pendingIntent(context, R.id.action_weather),
            autoCancel = true,
            isAlarm = useAlarm,
            category = NotificationCompat.CATEGORY_STATUS
        )
        DependencyRegistry.get<NotificationSubsystem>()
            .send(STORM_ALERT_NOTIFICATION_ID, notification)
        getAppService<Logger>().info(TAG, "Storm alert sent")
    }

    override fun dismiss() {
        Notify.cancel(context, STORM_ALERT_NOTIFICATION_ID)
    }

    companion object {
        private const val STORM_ALERT_NOTIFICATION_ID = 74309823
        const val STORM_CHANNEL_ID = "Alerts"
        private const val NOTIFICATION_GROUP_STORM = "trail_sense_storm"
        private const val TAG = "StormAlerter"

    }
}

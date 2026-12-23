package com.kylecorry.trail_sense.tools.navigation.infrastructure.alerts

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.core.app.NotificationCompat
import com.kylecorry.andromeda.notify.Notify
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.alerts.AlertMode
import com.kylecorry.trail_sense.shared.alerts.NotificationSubsystem
import com.kylecorry.trail_sense.shared.navigation.NavigationUtils
import com.kylecorry.trail_sense.tools.navigation.NavigationToolRegistration
import com.kylecorry.trail_sense.tools.navigation.domain.Destination
import com.kylecorry.trail_sense.tools.navigation.domain.guidance.Guidance
import com.kylecorry.trail_sense.tools.navigation.infrastructure.NavigationFormatter

class NavigationAlerter(private val context: Context) {

    private val prefs by lazy { getAppService<UserPreferences>() }
    private val formatter by lazy { getAppService<FormatService>() }
    private val navigationFormatter by lazy { NavigationFormatter(context, formatter, prefs) }
    private val notifications by lazy { getAppService<NotificationSubsystem>() }

    fun alertArrived(destination: Destination) {
        send(
            ARRIVED_NOTIFICATION_ID,
            prefs.navigation.arrivedAlertMode,
            NavigationToolRegistration.NOTIFICATION_CHANNEL_ARRIVED_ALERT,
            NavigationToolRegistration.NOTIFICATION_CHANNEL_ARRIVED_ALARM,
            context.getString(R.string.navigation_arrived),
            navigationFormatter.formatName(destination),
            R.drawable.ic_check
        )
    }

    fun alertOffTrack(destination: Destination, guidance: Guidance) {
        send(
            OFF_TRACK_NOTIFICATION_ID,
            prefs.navigation.offTrackAlertMode,
            NavigationToolRegistration.NOTIFICATION_CHANNEL_OFF_TRACK_ALERT,
            NavigationToolRegistration.NOTIFICATION_CHANNEL_OFF_TRACK_ALARM,
            context.getString(R.string.navigation_off_track),
            formatter.join(
                navigationFormatter.formatName(destination),
                navigationFormatter.formatOffRouteDistance(guidance),
                separator = FormatService.Separator.Dot
            ),
            R.drawable.ic_alert
        )
    }

    fun dismissArrived() {
        notifications.cancel(ARRIVED_NOTIFICATION_ID)
    }

    fun dismissOffTrack() {
        notifications.cancel(OFF_TRACK_NOTIFICATION_ID)
    }

    @Suppress("LongParameterList")
    private fun send(
        id: Int,
        mode: AlertMode,
        alertChannel: String,
        alarmChannel: String,
        title: String,
        text: String,
        @DrawableRes icon: Int
    ) {
        if (mode == AlertMode.Off) return
        val useAlarm = mode == AlertMode.Alarm
        val notification = Notify.alert(
            context,
            if (useAlarm) alarmChannel else alertChannel,
            title,
            text,
            icon,
            group = NOTIFICATION_GROUP,
            intent = NavigationUtils.pendingIntent(context, R.id.action_navigation),
            autoCancel = true,
            isAlarm = useAlarm,
            category = NotificationCompat.CATEGORY_STATUS
        )
        notifications.send(id, notification)
    }

    companion object {
        const val ARRIVED_NOTIFICATION_ID = 578881
        const val OFF_TRACK_NOTIFICATION_ID = 578882
        private const val NOTIFICATION_GROUP = "trail_sense_navigation_alerts"
    }
}

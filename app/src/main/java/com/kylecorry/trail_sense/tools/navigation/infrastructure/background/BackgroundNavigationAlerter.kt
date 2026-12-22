package com.kylecorry.trail_sense.tools.navigation.infrastructure.background

import android.app.Notification
import android.content.Context
import androidx.core.app.NotificationCompat
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.alerts.IValueAlerter
import com.kylecorry.trail_sense.shared.alerts.NotificationSubsystem
import com.kylecorry.trail_sense.shared.navigation.NavigationUtils
import kotlin.math.roundToInt

class BackgroundNavigationAlerter(private val context: Context) : IValueAlerter<BackgroundGuidance> {

    override fun alert(value: BackgroundGuidance) {
        getAppService<NotificationSubsystem>().send(NOTIFICATION_ID, getNotification(value))
    }

    fun getNotification(guidance: BackgroundGuidance): Notification {
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(guidance.title)
            .setContentText(guidance.text)
            .setSubText(guidance.status)
            .setSmallIcon(R.drawable.ic_beacon)
            .setContentIntent(NavigationUtils.pendingIntent(context, R.id.action_navigation))
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setGroup(NOTIFICATION_GROUP)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
        guidance.progress?.let {
            builder.setProgress(MAX_PROGRESS, (it * MAX_PROGRESS).roundToInt(), false)
        }
        return builder.build()
    }

    companion object {
        const val CHANNEL_ID = "background_navigation"
        const val NOTIFICATION_ID = 578880
        private const val NOTIFICATION_GROUP = "trail_sense_background_navigation"
        private const val MAX_PROGRESS = 100
    }
}

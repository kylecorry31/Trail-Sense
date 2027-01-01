package com.kylecorry.trail_sense.tools.navigation.infrastructure.background

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.alerts.IValueAlerter
import com.kylecorry.trail_sense.shared.alerts.NotificationSubsystem
import com.kylecorry.trail_sense.shared.navigation.NavigationUtils
import com.kylecorry.trail_sense.shared.preferences.SessionStateSubsystem
import kotlin.math.roundToInt

class BackgroundNavigationAlerter(private val context: Context) : IValueAlerter<BackgroundGuidance> {

    private val sessionState = getAppService<SessionStateSubsystem>().preferences

    override fun alert(value: BackgroundGuidance) {
        if (isDismissed()) return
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
            // WHY: A service restart must post a notification, but a dismissed one can't return as a Live Update
            .setRequestPromotedOngoing(!isDismissed())
            .setDeleteIntent(dismissedIntent())
            .setSilent(true)
            .setShowWhen(false)
        guidance.progress?.let {
            builder.setProgress(MAX_PROGRESS, (it * MAX_PROGRESS).roundToInt(), false)
        }
        return builder.build()
    }

    fun onDismissed() {
        sessionState.putBoolean(DISMISSED_KEY, true)
    }

    fun resetDismissed() {
        sessionState.remove(DISMISSED_KEY)
    }

    private fun isDismissed(): Boolean {
        return sessionState.getBoolean(DISMISSED_KEY) == true
    }

    private fun dismissedIntent(): PendingIntent {
        return PendingIntent.getBroadcast(
            context,
            NOTIFICATION_ID,
            Intent(context, BackgroundNavigationDismissedReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val CHANNEL_ID = "background_navigation"
        const val NOTIFICATION_ID = 578880
        private const val NOTIFICATION_GROUP = "trail_sense_background_navigation"
        private const val MAX_PROGRESS = 100
        private const val DISMISSED_KEY = "background_navigation_dismissed"
    }
}

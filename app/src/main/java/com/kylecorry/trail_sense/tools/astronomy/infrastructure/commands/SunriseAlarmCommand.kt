package com.kylecorry.trail_sense.tools.astronomy.infrastructure.commands

import android.content.Context
import androidx.core.app.NotificationCompat
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.notify.Notify
import com.kylecorry.andromeda.permissions.Permissions
import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.alerts.AlertMode
import com.kylecorry.trail_sense.shared.alerts.NotificationSubsystem
import com.kylecorry.trail_sense.shared.commands.CoroutineCommand
import com.kylecorry.trail_sense.shared.logging.Logger
import com.kylecorry.trail_sense.shared.navigation.NavigationUtils
import com.kylecorry.trail_sense.shared.sensors.LocationSubsystem
import com.kylecorry.trail_sense.tools.astronomy.AstronomyToolRegistration
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyService
import com.kylecorry.trail_sense.tools.astronomy.domain.SunAlertPlanner
import com.kylecorry.trail_sense.tools.astronomy.infrastructure.receivers.SunriseAlarmReceiver
import java.time.Duration
import java.time.ZonedDateTime

class SunriseAlarmCommand(private val context: Context) : CoroutineCommand {

    private val location by lazy { LocationSubsystem.getInstance(context) }
    private val userPrefs by lazy { UserPreferences(context) }
    private val astronomyService = AstronomyService()

    private val alertWindowAfter = Duration.ofMinutes(5)

    override suspend fun execute() = onDefault {
        val now = ZonedDateTime.now()

        if (location.location == Coordinate.zero) {
            setAlarm(now.plusDays(1), "no location available")
            return@onDefault
        }

        val alertDuration = Duration.ofMinutes(userPrefs.astronomy.sunriseAlertMinutesBefore)
        val suntimesMode = userPrefs.astronomy.sunTimesMode
        val coordinate = location.location

        val plan = SunAlertPlanner(alertDuration, alertWindowAfter).plan(
            now,
            userPrefs.astronomy.sunriseAlertLastSent
        ) { astronomyService.getSunTimes(coordinate, suntimesMode, it).rise }

        plan.eventToAlert?.let { sendNotification(it) }
        setAlarm(plan.nextRun, plan.reason)
    }

    private fun sendNotification(sunrise: ZonedDateTime) {

        userPrefs.astronomy.setSunriseAlertLastSentDate(sunrise.toLocalDate())

        val formatService = FormatService.getInstance(context)
        val formattedTime = formatService.formatTime(sunrise.toLocalTime(), false)

        val openIntent = NavigationUtils.pendingIntent(context, R.id.action_astronomy)

        val useAlarm = userPrefs.astronomy.sunriseAlertMode == AlertMode.Alarm
        val notificationChannel = if (useAlarm) {
            AstronomyToolRegistration.NOTIFICATION_CHANNEL_SUNRISE_ALARM
        } else {
            AstronomyToolRegistration.NOTIFICATION_CHANNEL_SUNRISE_ALERT
        }
        val notification = Notify.alert(
            context,
            notificationChannel,
            context.getString(R.string.sunrise_alert_notification_title),
            context.getString(
                R.string.sunrise_alert_notification_text,
                formattedTime
            ),
            R.drawable.ic_sunrise_notification,
            intent = openIntent,
            autoCancel = true,
            isAlarm = useAlarm,
            category = NotificationCompat.CATEGORY_REMINDER
        )

        DependencyRegistry.get<NotificationSubsystem>().send(NOTIFICATION_ID, notification)
        getAppService<Logger>().info(TAG, "Sunrise alert sent")
    }

    private fun setAlarm(time: ZonedDateTime, reason: String) {
        val scheduler = SunriseAlarmReceiver.scheduler(context)
        scheduler.cancel()
        val instant = time.toInstant()
        scheduler.once(instant)
        getAppService<Logger>().info(
            TAG,
            "Scheduled next run at $instant (exact: ${Permissions.canScheduleExactAlarms(context)}): $reason"
        )
    }

    companion object {
        const val TAG = "SunriseAlarmCommand"
        const val NOTIFICATION_ID = 1232
        const val NOTIFICATION_CHANNEL_ID = "Sunrise alert"
    }

}

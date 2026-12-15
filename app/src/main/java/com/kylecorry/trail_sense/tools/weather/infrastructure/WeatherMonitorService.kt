package com.kylecorry.trail_sense.tools.weather.infrastructure

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import com.kylecorry.andromeda.background.IAlwaysOnTaskScheduler
import com.kylecorry.andromeda.background.TaskSchedulerFactory
import com.kylecorry.andromeda.background.services.ForegroundInfo
import com.kylecorry.andromeda.background.services.IntervalService
import com.kylecorry.andromeda.notify.Notify
import com.kylecorry.andromeda.permissions.Permissions
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.extensions.tryStartForegroundOrNotify
import com.kylecorry.trail_sense.shared.logging.Logger
import com.kylecorry.trail_sense.shared.permissions.canStartLocationForegroundService
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.weather.WeatherToolRegistration
import com.kylecorry.trail_sense.tools.weather.infrastructure.alerts.CurrentWeatherAlerter
import com.kylecorry.trail_sense.tools.weather.infrastructure.subsystem.WeatherSubsystem
import java.time.Duration

class WeatherMonitorService :
    IntervalService(wakelockDuration = Duration.ofSeconds(60), useOneTimeWorkers = true) {

    private val prefs by lazy { UserPreferences(applicationContext) }

    @SuppressLint("InlinedApi")
    override fun getForegroundInfo(): ForegroundInfo {
        return ForegroundInfo(
            WEATHER_NOTIFICATION_ID,
            CurrentWeatherAlerter.getDefaultNotification(applicationContext),
            if (!Permissions.canStartLocationForegroundService(applicationContext)) {
                listOf(ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                // WHY: Experimental fix for security exception crashes seen on Android 14 (possibly an Android bug)
                listOf(
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            }
        )
    }

    override val uniqueId: Int
        get() = 2387092

    override val period: Duration
        get() = prefs.weather.weatherUpdateFrequency

    override suspend fun doWork() {
        WeatherSubsystem.getInstance(applicationContext).updateWeather()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getAppService<Logger>().info(TAG, "Started (period: $period, restarted by system: ${intent == null})")
        isRunning = true
        return tryStartForegroundOrNotify {
            super.onStartCommand(intent, flags, startId)
        }
    }

    override fun onDestroy() {
        getAppService<Logger>().info(TAG, "Stopped")
        isRunning = false
        stopService(true)
        super.onDestroy()
    }

    companion object {

        const val WEATHER_NOTIFICATION_ID = 1
        private const val TAG = "WeatherMonitorService"

        var isRunning = false
            private set

        fun start(context: Context) {
            scheduler(context).start()
        }

        fun stop(context: Context) {
            scheduler(context).cancel()
            Notify.cancel(context, WEATHER_NOTIFICATION_ID)
        }

        fun restart(context: Context) {
            val service =
                Tools.getService(context, WeatherToolRegistration.SERVICE_WEATHER_MONITOR) ?: return
            if (service.isEnabled() && !service.isBlocked()) {
                stop(context)
                start(context)
            }
        }

        private fun scheduler(context: Context): IAlwaysOnTaskScheduler {
            return TaskSchedulerFactory(context).alwaysOn(
                WeatherMonitorService::class.java,
                foreground = true
            )
        }

    }
}

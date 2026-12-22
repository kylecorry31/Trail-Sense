package com.kylecorry.trail_sense.tools.paths.infrastructure.services

import android.content.Context
import com.kylecorry.andromeda.background.IAlwaysOnTaskScheduler
import com.kylecorry.andromeda.background.TaskSchedulerFactory
import com.kylecorry.andromeda.background.services.ForegroundInfo
import com.kylecorry.andromeda.sense.location.GPSPowerUsage
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.sensors.gps.LocationIntervalService
import com.kylecorry.trail_sense.tools.paths.PathsToolRegistration
import com.kylecorry.trail_sense.tools.paths.infrastructure.alerts.BacktrackAlerter
import com.kylecorry.trail_sense.tools.paths.infrastructure.commands.BacktrackCommand
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import kotlinx.coroutines.sync.Mutex
import java.time.Duration

class BacktrackService : LocationIntervalService(TAG) {
    private val prefs by lazy { getAppService<UserPreferences>() }

    override val uniqueId: Int
        get() = 7238542

    override val holdWakelockWhenBelowThreshold: Boolean
        get() = prefs.paths.backtrackKeepDeviceAwake

    override val gpsPowerUsage: GPSPowerUsage
        get() = prefs.paths.backtrackGPSPowerUsage

    override val canWakeWithLocationUpdates: Boolean
        get() = !prefs.paths.backtrackKeepDeviceAwake

    override fun getForegroundInfo(): ForegroundInfo {
        val units = prefs.baseDistanceUnits
        return ForegroundInfo(
            BacktrackAlerter.NOTIFICATION_ID,
            BacktrackAlerter.getNotification(this, Distance.from(0f, units))
        )
    }


    override val period: Duration
        get() = prefs.paths.backtrackRecordFrequency

    private val recordLock = Mutex()

    override suspend fun onInterval() {
        if (!recordLock.tryLock()) {
            return
        }

        try {
            BacktrackCommand(this).execute()
        } finally {
            recordLock.unlock()
        }
    }

    override fun onRunningChanged(isRunning: Boolean) {
        BacktrackService.isRunning = isRunning
    }

    companion object {
        const val FOREGROUND_CHANNEL_ID = "Backtrack"
        private const val TAG = "BacktrackService"

        var isRunning = false
            private set(value) {
                field = value
                Tools.broadcast(PathsToolRegistration.BROADCAST_BACKTRACK_STATE_CHANGED)
            }

        fun start(context: Context) {
            scheduler(context).start()
        }

        fun stop(context: Context) {
            scheduler(context).cancel()
        }

        private fun scheduler(context: Context): IAlwaysOnTaskScheduler {
            return TaskSchedulerFactory(context).alwaysOn(
                BacktrackService::class.java,
                foreground = true
            )
        }

    }

}

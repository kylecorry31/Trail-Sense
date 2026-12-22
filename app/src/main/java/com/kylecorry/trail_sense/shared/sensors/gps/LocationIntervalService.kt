package com.kylecorry.trail_sense.shared.sensors.gps

import android.content.Intent
import com.kylecorry.andromeda.background.services.IntervalService
import com.kylecorry.andromeda.sense.location.GPS
import com.kylecorry.andromeda.sense.location.GPSPowerUsage
import com.kylecorry.andromeda.sense.location.LocationRequestConfig
import com.kylecorry.luna.time.CoroutineTimer
import com.kylecorry.luna.time.FlowableTimer
import com.kylecorry.luna.time.ITimer
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.extensions.tryStartForegroundOrNotify
import com.kylecorry.trail_sense.shared.logging.Logger
import kotlinx.coroutines.CancellationException
import java.time.Duration

abstract class LocationIntervalService(private val logTag: String) :
    IntervalService(wakelockDuration = Duration.ofSeconds(60), useOneTimeWorkers = true) {

    protected abstract val gpsPowerUsage: GPSPowerUsage

    /** Whether location updates can wake the device for short intervals, instead of a timer which can be delayed. */
    protected abstract val canWakeWithLocationUpdates: Boolean

    protected abstract suspend fun onInterval()

    protected abstract fun onRunningChanged(isRunning: Boolean)

    override fun getNonWorkerTimer(action: suspend () -> Unit): ITimer {
        val useLocationUpdates = canWakeWithLocationUpdates &&
                GPSSourceSelector(this).getSource(useCache = false) == GPSSource.Device

        if (!useLocationUpdates) {
            getAppService<Logger>().info(logTag, "Using a coroutine timer")
            return CoroutineTimer { action() }
        }

        getAppService<Logger>().info(logTag, "Using location updates as the timer")

        return FlowableTimer({ periodMillis ->
            // WHY: CustomGPS isn't used because the GPS is only a wakeup source here, which also warms it up for the work
            GPS(
                this,
                LocationRequestConfig(frequency = Duration.ofMillis(periodMillis), powerUsage = gpsPowerUsage)
            )
        }, action = action)
    }

    @Suppress("TooGenericExceptionCaught")
    final override suspend fun doWork() {
        try {
            onInterval()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            getAppService<Logger>().error(logTag, "Unable to complete the interval work", e)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getAppService<Logger>().info(
            logTag,
            "Started (period: $period, wake with location: $canWakeWithLocationUpdates, " +
                    "restarted by system: ${intent == null || flags and START_FLAG_REDELIVERY != 0})"
        )
        onRunningChanged(true)
        return tryStartForegroundOrNotify {
            super.onStartCommand(intent, flags, startId)
        }
    }

    override fun onDestroy() {
        getAppService<Logger>().info(logTag, "Stopped")
        onRunningChanged(false)
        stopService(true)
        super.onDestroy()
    }
}

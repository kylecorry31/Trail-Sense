package com.kylecorry.trail_sense.tools.flashlight.infrastructure

import android.app.Notification
import android.content.Context
import android.content.Intent
import com.kylecorry.andromeda.background.services.AndromedaService
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.core.system.Intents
import com.kylecorry.luna.time.CoroutineTimer
import com.kylecorry.luna.topics.generic.replay
import com.kylecorry.andromeda.notify.Notify
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.alerts.NotificationSubsystem
import com.kylecorry.trail_sense.shared.logging.Logger
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.tools.flashlight.domain.FlashlightMode
import java.time.Duration
import java.time.Instant

class FlashlightService : AndromedaService() {

    private val flashlight by lazy { FlashlightSubsystem.getInstance(this) }
    private val cache by lazy { PreferencesSubsystem.getInstance(this).preferences }

    private var strategy: IFlashlightStrategy? = null

    private val topic by lazy { flashlight.mode.replay() }

    private val offTimer = CoroutineTimer {
        val end = stopAt
        if (end != null && end <= Instant.now() && flashlight.getMode() != FlashlightMode.Off) {
            flashlight.set(FlashlightMode.Off)
        }
    }

    private var stopAt: Instant? = null

    private fun getNotification(): Notification {
        return Notify.persistent(
            this,
            CHANNEL_ID,
            getString(R.string.flashlight_title),
            getString(R.string.tap_to_turn_off),
            R.drawable.flashlight,
            intent = FlashlightOffReceiver.pendingIntent(this),
            group = NOTIFICATION_GROUP_FLASHLIGHT,
            showForegroundImmediate = true
        )
    }

    override fun onDestroy() {
        getAppService<Logger>().info(TAG, "Stopped")
        flashlight.stopSystemMonitor()
        topic.unsubscribe(this::onStateChanged)
        offTimer.stop()
        strategy?.stop()
        Notify.cancel(this, NOTIFICATION_ID)
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getAppService<Logger>().info(TAG, "Started (restarted by system: ${intent == null})")
        flashlight.startSystemMonitor()
        if (intent == null) {
            // WHY: Android turns the torch off when the process dies, but leaves the notification up
            stopSelf()
            return START_NOT_STICKY
        }
        DependencyRegistry.get<NotificationSubsystem>().send(NOTIFICATION_ID, getNotification())
        topic.subscribe(this::onStateChanged)
        stopAt = cache.getInstant(getString(R.string.pref_flashlight_timeout_instant))
        offTimer.interval(1000)
        return START_STICKY
    }

    private fun onStateChanged(mode: FlashlightMode): Boolean {
        when (mode) {
            FlashlightMode.Torch -> switchStrategy(TorchFlashlightStrategy(flashlight))
            FlashlightMode.Sos -> switchStrategy(SosFlashlightStrategy(flashlight))
            FlashlightMode.Off -> switchStrategy(null)
            else -> switchStrategy(StrobeFlashlightStrategy(flashlight, getInterval(mode)))
        }
        return true
    }

    private fun getInterval(mode: FlashlightMode): Duration {
        val frequency = when (mode) {
            FlashlightMode.Off -> 1
            FlashlightMode.Torch -> 1
            FlashlightMode.Strobe1 -> 1
            FlashlightMode.Strobe2 -> 2
            FlashlightMode.Strobe3 -> 3
            FlashlightMode.Strobe4 -> 4
            FlashlightMode.Strobe5 -> 5
            FlashlightMode.Strobe6 -> 6
            FlashlightMode.Strobe7 -> 7
            FlashlightMode.Strobe8 -> 8
            FlashlightMode.Strobe9 -> 9
            FlashlightMode.Strobe200 -> 200
            FlashlightMode.Sos -> 1
        }
        return Duration.ofMillis(1000L / frequency)
    }

    private fun switchStrategy(newStrategy: IFlashlightStrategy?) {
        strategy?.stop()
        if (newStrategy is SosFlashlightStrategy || newStrategy is StrobeFlashlightStrategy) {
            acquireWakelock()
        } else {
            releaseWakelock()
        }
        strategy = newStrategy
        strategy?.start()
    }

    companion object {
        const val CHANNEL_ID = "Flashlight"
        const val NOTIFICATION_ID = 983589
        private const val TAG = "FlashlightService"
        private const val NOTIFICATION_GROUP_FLASHLIGHT = "trail_sense_flashlight"

        fun intent(context: Context): Intent {
            return Intent(context.applicationContext, FlashlightService::class.java)
        }

        fun start(context: Context) {
            Intents.startService(context.applicationContext, intent(context), false)
        }

        fun stop(context: Context) {
            context.stopService(intent(context))
            Notify.cancel(context, NOTIFICATION_ID)
        }
    }
}

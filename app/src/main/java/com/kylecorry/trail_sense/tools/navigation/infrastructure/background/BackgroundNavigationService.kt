package com.kylecorry.trail_sense.tools.navigation.infrastructure.background

import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.kylecorry.andromeda.background.IAlwaysOnTaskScheduler
import com.kylecorry.andromeda.background.TaskSchedulerFactory
import com.kylecorry.andromeda.background.services.ForegroundInfo
import com.kylecorry.andromeda.sense.location.GPSPowerUsage
import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.luna.concurrency.onMain
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.logging.Logger
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.shared.sensors.SensorSubsystem
import com.kylecorry.trail_sense.shared.sensors.altimeter.CachingAltimeterWrapper
import com.kylecorry.trail_sense.shared.sensors.gps.LocationIntervalService
import com.kylecorry.trail_sense.shared.sensors.gps.modules.CacheGPSModule
import com.kylecorry.trail_sense.tools.navigation.NavigationToolRegistration
import com.kylecorry.trail_sense.tools.navigation.infrastructure.Navigator
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant

class BackgroundNavigationService : LocationIntervalService(TAG) {

    data class Config(val period: Duration, val powerUsage: GPSPowerUsage, val requestLocation: Boolean)

    private val prefs by lazy { getAppService<UserPreferences>() }
    private val preferenceChanges by lazy { getAppService<PreferencesSubsystem>().preferences.onChange }
    private val navigator by lazy { getAppService<Navigator>() }
    private val guidanceProvider by lazy { BackgroundGuidanceProvider(this) }
    private val alerter by lazy { BackgroundNavigationAlerter(this) }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val updateRequests = Channel<Unit>(Channel.CONFLATED)
    private val updateLock = Mutex()
    private var lastGuidance: BackgroundGuidance? = null
    private var requestLocation = false

    override val uniqueId: Int
        get() = 7238543

    override val period: Duration
        get() = prefs.navigation.backgroundNavigationInterval

    override val holdWakelockWhenBelowThreshold: Boolean
        get() = false

    override val gpsPowerUsage: GPSPowerUsage
        get() = prefs.gps.powerUsage

    override val canWakeWithLocationUpdates: Boolean
        get() = requestLocation

    override fun getForegroundInfo(): ForegroundInfo {
        val guidance = lastGuidance ?: BackgroundGuidance(getString(R.string.navigation), getString(R.string.loading))
        return ForegroundInfo(BackgroundNavigationAlerter.NOTIFICATION_ID, alerter.getNotification(guidance))
    }

    override fun onCreate() {
        super.onCreate()
        preferenceChanges.subscribe(this::onPreferenceChanged)
        Tools.subscribe(NavigationToolRegistration.BROADCAST_DESTINATION_CHANGED, this::onNavigationChanged)
        Tools.subscribe(NavigationToolRegistration.BROADCAST_GUIDANCE_CHANGED, this::onNavigationChanged)
        scope.launch {
            for (request in updateRequests) {
                updateNotification()
                delay(NOTIFICATION_MIN_INTERVAL.toMillis())
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        requestLocation = intent?.getBooleanExtra(EXTRA_REQUEST_LOCATION, false) == true
        config = getConfig(prefs, requestLocation)
        startTime = startTime ?: Instant.now()
        val result = super.onStartCommand(intent, flags, startId)
        updateRequests.trySend(Unit)
        // WHY: The intent is needed to know if the location is used when the system restarts the service
        return if (result == START_STICKY) START_REDELIVER_INTENT else result
    }

    override fun onRunningChanged(isRunning: Boolean) {
        BackgroundNavigationService.isRunning = isRunning
    }

    override fun onDestroy() {
        preferenceChanges.unsubscribe(this::onPreferenceChanged)
        Tools.unsubscribe(NavigationToolRegistration.BROADCAST_DESTINATION_CHANGED, this::onNavigationChanged)
        Tools.unsubscribe(NavigationToolRegistration.BROADCAST_GUIDANCE_CHANGED, this::onNavigationChanged)
        scope.cancel()
        super.onDestroy()
    }

    override suspend fun onInterval() {
        if (requestLocation) {
            getAppService<SensorSubsystem>().getLocationAndElevation(SensorSubsystem.SensorRefreshPolicy.Refresh)
        } else {
            updateNotification()
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun updateNotification() = updateLock.withLock {
        try {
            val destination = navigator.getDestination()
            if (destination == null) {
                Tools.getService(this, NavigationToolRegistration.SERVICE_BACKGROUND_NAVIGATION)?.restart()
                return@withLock
            }
            val guidance = onDefault { guidanceProvider.getGuidance(destination, startTime ?: Instant.now()) }
            if (guidance == lastGuidance) return@withLock
            // WHY: The service is destroyed on the main thread, so this can't bring back the removed notification
            onMain {
                if (isRunning) {
                    alerter.alert(guidance)
                    lastGuidance = guidance
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            getAppService<Logger>().error(TAG, "Unable to update the guidance", e)
        }
    }

    private fun onPreferenceChanged(key: String): Boolean {
        if (key !in sensorCacheKeys) {
            updateRequests.trySend(Unit)
        }
        return true
    }

    private suspend fun onNavigationChanged(@Suppress("UNUSED_PARAMETER") data: Bundle) {
        updateRequests.send(Unit)
    }

    companion object {
        private const val TAG = "BackgroundNavigationService"
        private const val EXTRA_REQUEST_LOCATION = "request_location"
        private val NOTIFICATION_MIN_INTERVAL = Duration.ofSeconds(1)

        // WHY: Sensor readings are cached as preferences before the navigator has updated the guidance for them
        private val sensorCacheKeys = setOf(
            CacheGPSModule.LAST_GPS,
            CachingAltimeterWrapper.LAST_ALTITUDE_KEY,
            CachingAltimeterWrapper.LAST_UPDATE_KEY
        )

        @Volatile
        var isRunning = false
            private set

        @Volatile
        var config: Config? = null
            private set

        @Volatile
        private var startTime: Instant? = null

        fun getConfig(prefs: UserPreferences, requestLocation: Boolean): Config {
            return Config(
                prefs.navigation.backgroundNavigationInterval,
                prefs.gps.powerUsage,
                requestLocation
            )
        }

        fun start(context: Context, config: Config) {
            this.config = config
            scheduler(context, Bundle().apply {
                putBoolean(EXTRA_REQUEST_LOCATION, config.requestLocation)
            }).start()
        }

        /** Applies a new [config] while keeping the guidance from the last fix. */
        fun restart(context: Context, config: Config) {
            scheduler(context).cancel()
            start(context, config)
        }

        fun stop(context: Context) {
            config = null
            startTime = null
            scheduler(context).cancel()
            BackgroundNavigationAlerter(context).resetDismissed()
        }

        private fun scheduler(context: Context, input: Bundle? = null): IAlwaysOnTaskScheduler {
            return TaskSchedulerFactory(context).alwaysOn(
                BackgroundNavigationService::class.java,
                foreground = true,
                data = input
            )
        }
    }
}

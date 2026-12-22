package com.kylecorry.trail_sense.tools.navigation.services

import android.content.Context
import android.os.Bundle
import com.kylecorry.andromeda.permissions.Permissions
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.receivers.ServiceRestartAlerter
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.extensions.tryStartForegroundOrNotify
import com.kylecorry.trail_sense.shared.logging.Logger
import com.kylecorry.trail_sense.shared.permissions.canStartLocationForegroundService
import com.kylecorry.trail_sense.shared.permissions.isAppForeground
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.shared.sensors.gps.GPSLocationSource
import com.kylecorry.trail_sense.tools.navigation.NavigationToolRegistration
import com.kylecorry.trail_sense.tools.navigation.infrastructure.Navigator
import com.kylecorry.trail_sense.tools.navigation.infrastructure.background.BackgroundNavigationService
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolService
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration

class BackgroundNavigationToolService(private val context: Context) : ToolService {

    private val prefs = getAppService<UserPreferences>()
    private val sharedPreferences = getAppService<PreferencesSubsystem>().preferences
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val configPrefKeys = listOf(
        R.string.pref_background_navigation_enabled,
        R.string.pref_background_navigation_interval,
        R.string.pref_low_power_mode_background_navigation,
        R.string.pref_low_power_mode,
        R.string.pref_location_source,
        R.string.pref_gps_power_usage
    ).map { context.getString(it) }

    override val id: String = NavigationToolRegistration.SERVICE_BACKGROUND_NAVIGATION

    override val name: String = context.getString(R.string.background_navigation)

    init {
        sharedPreferences.onChange.subscribe(this::onPreferenceChanged)
        Tools.subscribe(NavigationToolRegistration.BROADCAST_DESTINATION_CHANGED, this::onDestinationChanged)
    }

    override fun getFrequency(): Duration {
        return prefs.navigation.backgroundNavigationInterval
    }

    override fun isRunning(): Boolean {
        return BackgroundNavigationService.isRunning
    }

    override fun isEnabled(): Boolean {
        return prefs.navigation.isBackgroundNavigationEnabled
    }

    override fun isBlocked(): Boolean {
        return prefs.isLowPowerModeOn && prefs.navigation.lowPowerModeDisablesBackgroundNavigation
    }

    override suspend fun enable() {
        prefs.navigation.isBackgroundNavigationEnabled = true
        restart()
    }

    override suspend fun disable() {
        prefs.navigation.isBackgroundNavigationEnabled = false
        restart()
    }

    override suspend fun restart() = lock.withLock {
        val destination = if (isEnabled() && !isBlocked()) {
            getAppService<Navigator>().getDestination()
        } else {
            null
        }
        if (destination == null) {
            stop()
            return@withLock
        }

        val config = BackgroundNavigationService.getConfig(
            prefs,
            destination.usesLocation && prefs.gps.locationSource != GPSLocationSource.Manual
        )
        if (isRunning() && BackgroundNavigationService.config == config) {
            return@withLock
        }

        if (!Permissions.canStartLocationForegroundService(context)) {
            ServiceRestartAlerter(context).alert()
            getAppService<Logger>().warn(TAG, "Cannot start: missing location permission for foreground service")
            return@withLock
        }

        tryStartForegroundOrNotify(context) {
            if (isRunning()) {
                BackgroundNavigationService.restart(context, config)
            } else {
                BackgroundNavigationService.start(context, config)
            }
        }
    }

    override suspend fun stop() {
        BackgroundNavigationService.stop(context)
    }

    private fun onPreferenceChanged(key: String): Boolean {
        if (key in configPrefKeys) {
            scope.launch { restart() }
        }
        return true
    }

    private suspend fun onDestinationChanged(@Suppress("UNUSED_PARAMETER") data: Bundle) {
        // WHY: The navigator announces its restored destination in the background, where Android may block the start
        if (isRunning() || isAppForeground()) {
            restart()
        }
    }

    private companion object {
        val lock = Mutex()
        const val TAG = "BackgroundNavigation"
    }
}

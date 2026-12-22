package com.kylecorry.trail_sense.tools.navigation.infrastructure.background

import android.content.Context
import com.kylecorry.sol.units.Speed
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.sensors.LocationSubsystem
import com.kylecorry.trail_sense.shared.sensors.SensorService
import com.kylecorry.trail_sense.shared.sensors.SensorSubsystem
import com.kylecorry.trail_sense.shared.sensors.gps.GPSSource
import com.kylecorry.trail_sense.shared.sensors.gps.GPSSourceSelector
import com.kylecorry.trail_sense.tools.navigation.domain.Destination
import com.kylecorry.trail_sense.tools.navigation.domain.NavigationBearingCalculator
import com.kylecorry.trail_sense.tools.navigation.domain.NavigationService
import com.kylecorry.trail_sense.tools.navigation.domain.guidance.Guidance
import com.kylecorry.trail_sense.tools.navigation.infrastructure.NavigationFormatter
import com.kylecorry.trail_sense.tools.navigation.infrastructure.Navigator
import java.time.Duration
import java.time.Instant

class BackgroundGuidanceProvider(private val context: Context) {

    private val prefs = getAppService<UserPreferences>()
    private val formatter = getAppService<FormatService>()
    private val navigationFormatter = NavigationFormatter(formatter, prefs)
    private val navigator = getAppService<Navigator>()
    private val location = getAppService<LocationSubsystem>()
    private val sensorSubsystem = getAppService<SensorSubsystem>()
    private val sensorService = getAppService<SensorService>()
    private val gpsSourceSelector = GPSSourceSelector(context)
    private val navigationService = NavigationService()

    suspend fun getGuidance(destination: Destination, startTime: Instant): BackgroundGuidance {
        val title = getTitle(destination)
        if (!destination.usesLocation) {
            return BackgroundGuidance(title, formatBearing(getGuidanceFromLocation(destination)))
        }

        val source = gpsSourceSelector.getSource(useCache = true)
        val isManual = source == GPSSource.Override
        val hasFix = source == GPSSource.Cache && location.locationTime >= startTime.minus(MAX_INITIAL_FIX_AGE)
        if (!isManual && !hasFix) {
            return BackgroundGuidance(title, context.getString(R.string.waiting_for_location))
        }

        val guidance = getGuidanceFromLocation(destination)
        val duration = navigationService.eta(guidance, getSpeed())
        return BackgroundGuidance(
            title,
            formatter.join(
                formatBearing(guidance),
                guidance.remainingDistance?.let { navigationFormatter.formatDistance(it) },
                duration?.let {
                    context.getString(
                        R.string.parenthesized_pair,
                        navigationFormatter.formatDuration(it),
                        navigationFormatter.formatArrival(it)
                    )
                },
                separator = FormatService.Separator.Dot
            ),
            if (isManual) {
                context.getString(R.string.manual_location)
            } else {
                context.getString(
                    R.string.updated_time_format,
                    formatter.formatTime(location.locationTime, includeSeconds = false)
                )
            },
            guidance.progress
        )
    }

    private fun getGuidanceFromLocation(destination: Destination): Guidance {
        val currentLocation = location.location
        val elevation = location.elevation
        if (destination is Destination.Path) {
            // WHY: The path navigator handles the same location change concurrently and may not have run yet
            destination.route.navigate(currentLocation, location.locationAccuracy)
        }
        val declination = NavigationBearingCalculator.getDeclination(
            currentLocation,
            elevation.meters().value,
            System.currentTimeMillis(),
            prefs.useAutoDeclination,
            prefs.declinationOverride
        )
        return navigator.getGuidance(destination, currentLocation, elevation, declination)
    }

    private suspend fun getSpeed(): Speed {
        return sensorSubsystem.getAverageWalkingSpeed() ?: sensorService.getGPS(useCache = true).speed
    }

    private fun getTitle(destination: Destination): String {
        return when (destination) {
            is Destination.Beacon -> formatter.formatBeaconName(destination.beacon)
            is Destination.Path -> destination.path.name ?: context.getString(R.string.path)
            is Destination.Bearing -> context.getString(R.string.bearing)
        }
    }

    private fun formatBearing(guidance: Guidance): String {
        return navigationFormatter.formatBearing(guidance.targetBearing.value)
    }

    private companion object {
        val MAX_INITIAL_FIX_AGE: Duration = Duration.ofMinutes(2)
    }
}

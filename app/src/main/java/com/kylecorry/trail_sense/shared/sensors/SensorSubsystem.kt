package com.kylecorry.trail_sense.shared.sensors

import android.annotation.SuppressLint
import android.content.Context
import com.kylecorry.andromeda.core.time.SystemZonedDateTimeProvider
import com.kylecorry.andromeda.permissions.Permissions
import com.kylecorry.andromeda.sense.location.IGPS
import com.kylecorry.andromeda.sense.readAll
import com.kylecorry.luna.cache.MemoryCachedValue
import com.kylecorry.luna.result.Result
import com.kylecorry.sol.math.MathExtensions.real
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.Speed
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.permissions.canGetLocationCustom
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.shared.sensors.altimeter.CachedAltimeter
import com.kylecorry.trail_sense.shared.sensors.altimeter.OverrideAltimeter
import com.kylecorry.trail_sense.shared.sensors.gps.GPSSource
import com.kylecorry.trail_sense.shared.sensors.gps.GPSSourceSelector
import com.kylecorry.trail_sense.shared.sensors.gps.TimezoneGPS
import com.kylecorry.trail_sense.shared.sensors.gps.modules.CacheGPSModule
import com.kylecorry.trail_sense.shared.sensors.overrides.CachedGPS
import com.kylecorry.trail_sense.shared.sensors.speedometer.AverageWalkingSpeedCalculator
import com.kylecorry.trail_sense.tools.paths.infrastructure.persistence.PathService
import com.kylecorry.trail_sense.tools.pedometer.domain.StepLengthPaceCalculator
import com.kylecorry.trail_sense.tools.pedometer.domain.StepTrackerService
import java.time.Duration
import java.util.Optional

class SensorSubsystem private constructor(private val context: Context) {
    private val sensorService by lazy { SensorService(context) }
    private val userPrefs by lazy { UserPreferences(context) }
    private val prefs by lazy { PreferencesSubsystem.getInstance(context).preferences }
    private val gpsSourceSelector by lazy { GPSSourceSelector(context) }
    private val timezoneGPS by lazy { TimezoneGPS() }

    private val averageWalkingSpeed = MemoryCachedValue<Optional<Speed>>(duration = Duration.ofMinutes(1))

    /**
     * Get the last known location without starting the GPS. May be stale.
     * @return the last known location, may be Coordinate.zero if the location is unknown
     */
    val lastKnownLocation: Coordinate
        get() {
            return when (gpsSourceSelector.getSource(useCache = true)) {
                GPSSource.Override -> userPrefs.gps.locationOverride
                GPSSource.Timezone -> timezoneGPS.location
                // WHY: The device GPS is never selected when using the cache
                else -> {
                    val cached = CacheGPSModule.getCachedData(prefs)
                    val override = userPrefs.gps.locationOverride
                    Coordinate(
                        cached?.latitude ?: override.latitude,
                        cached?.longitude ?: override.longitude
                    )
                }
            }
        }

    /**
     * Get the horizontal accuracy of the last known location without starting the GPS.
     * @return the accuracy, or null if it is unknown (ex. the location is overridden)
     */
    val lastKnownLocationAccuracy: Distance?
        get() {
            return when (gpsSourceSelector.getSource(useCache = true)) {
                GPSSource.Override, GPSSource.Timezone -> null
                else -> CacheGPSModule.getCachedData(prefs)?.horizontalAccuracy?.let { Distance.meters(it) }
            }
        }

    /**
     * Get the last known elevation without starting the altimeter. May be stale.
     * @return the last known elevation, may be Distance.meters(0f) if elevation is unknown
     */
    val lastKnownElevation: Distance
        get() {
            val mode = userPrefs.altimeterMode
            val altimeter = when (mode) {
                UserPreferences.AltimeterMode.Override -> OverrideAltimeter(context)
                UserPreferences.AltimeterMode.Barometer, UserPreferences.AltimeterMode.GPSBarometer, UserPreferences.AltimeterMode.DigitalElevationModel, UserPreferences.AltimeterMode.DigitalElevationModelBarometer -> CachedAltimeter(
                    context
                )

                UserPreferences.AltimeterMode.GPS -> if (Permissions.canGetLocationCustom(context)) CachedAltimeter(
                    context
                ) else OverrideAltimeter(context)
            }
            return Distance.meters(altimeter.altitude.real(0f))
        }

    /**
     * Get the current location
     * @param preferredPolicy the preferred policy for getting the location
     * @param timeout the maximum time to wait for the location
     * @return the location, may be Coordinate.zero if the location is unknown
     */
    suspend fun getLocation(
        preferredPolicy: SensorRefreshPolicy = SensorRefreshPolicy.RefreshIfInvalid,
        timeout: Duration = SensorService.GPS_READ_TIMEOUT
    ): Coordinate {
        if (preferredPolicy == SensorRefreshPolicy.Cache) {
            return lastKnownLocation
        }

        return readGPS(preferredPolicy, timeout).location
    }

    /**
     * Get the current location, without falling back to an older one when the GPS doesn't get a signal
     * @param preferredPolicy the preferred policy for getting the location
     * @param timeout the maximum time to wait for the location
     * @return the location, or null if the GPS didn't find it in time
     */
    suspend fun getLocationOrNull(
        preferredPolicy: SensorRefreshPolicy = SensorRefreshPolicy.RefreshIfInvalid,
        timeout: Duration = SensorService.GPS_READ_TIMEOUT
    ): Coordinate? {
        if (preferredPolicy == SensorRefreshPolicy.Cache) {
            return lastKnownLocation
        }

        val gps = readGPS(preferredPolicy, timeout)
        return gps.location.takeUnless { gps is CachedGPS || (gps is CustomGPS && !gps.hasValidReading) }
    }

    private suspend fun readGPS(preferredPolicy: SensorRefreshPolicy, timeout: Duration): IGPS {
        val gps = sensorService.getGPS(SensorService.SINGLE_FIX_GPS_FREQUENCY, tag = "SensorSubsystem.getLocation")

        readAll(
            listOf(gps),
            timeout,
            onlyIfInvalid = preferredPolicy == SensorRefreshPolicy.RefreshIfInvalid
        )

        return gps
    }

    /**
     * Get the current elevation
     * @param preferredPolicy the preferred policy for getting the elevation
     * @param timeout the maximum time to wait for the elevation
     * @return the elevation, may be Distance.meters(0f) if elevation is unknown
     */
    suspend fun getElevation(
        preferredPolicy: SensorRefreshPolicy = SensorRefreshPolicy.RefreshIfInvalid,
        timeout: Duration = SensorService.GPS_READ_TIMEOUT
    ): Distance {
        if (preferredPolicy == SensorRefreshPolicy.Cache) {
            return lastKnownElevation
        }

        val altimeter =
            sensorService.getAltimeter(
                frequency = SensorService.SINGLE_FIX_GPS_FREQUENCY,
                tag = "SensorSubsystem.getElevation"
            )

        readAll(
            listOf(altimeter),
            timeout,
            onlyIfInvalid = preferredPolicy == SensorRefreshPolicy.RefreshIfInvalid
        )

        return Distance.meters(altimeter.altitude)
    }

    /**
     * Get the current location and elevation using a single GPS reading
     * @param preferredPolicy the preferred policy for getting the readings
     * @param timeout the maximum time to wait for the readings
     * @return the location and elevation, which may be Coordinate.zero / Distance.meters(0f) if unknown
     */
    suspend fun getLocationAndElevation(
        preferredPolicy: SensorRefreshPolicy = SensorRefreshPolicy.RefreshIfInvalid,
        timeout: Duration = SensorService.GPS_READ_TIMEOUT
    ): Pair<Coordinate, Distance> {
        if (preferredPolicy == SensorRefreshPolicy.Cache) {
            return lastKnownLocation to lastKnownElevation
        }

        val gps = sensorService.getGPS(
            SensorService.SINGLE_FIX_GPS_FREQUENCY,
            tag = "SensorSubsystem.getLocationAndElevation"
        )
        val altimeter = sensorService.getAltimeter(gps = gps)

        readAll(
            listOf(gps, altimeter),
            timeout,
            onlyIfInvalid = preferredPolicy == SensorRefreshPolicy.RefreshIfInvalid
        )

        return gps.location to Distance.meters(altimeter.altitude)
    }

    /**
     * Get the current location and elevation. Only a manual location or a current device fix is
     * returned, never a time zone estimate or a stale device reading.
     * @param timeout the maximum time to wait for the readings
     * @return the location and elevation, or the reason a current location is not available
     */
    suspend fun getCurrentLocationAndElevation(
        timeout: Duration = SensorService.GPS_READ_TIMEOUT
    ): Result<Pair<Coordinate, Distance>, CurrentLocationError> {
        val source = gpsSourceSelector.getSource(useCache = false)
        when (source) {
            GPSSource.Timezone -> return Result.Err(CurrentLocationError.LocationNotSet)
            GPSSource.Cache -> return Result.Err(CurrentLocationError.LocationDisabled)
            GPSSource.Override, GPSSource.Device -> Unit
        }

        val gps = sensorService.getGPS(
            SensorService.SINGLE_FIX_GPS_FREQUENCY,
            tag = "SensorSubsystem.getCurrentLocationAndElevation"
        )
        val altimeter = sensorService.getAltimeter(gps = gps)

        readAll(listOf(gps, altimeter), timeout)

        // WHY: Only the GPS reading is checked, so an elevation timeout does not reject a fresh fix
        if (source == GPSSource.Device &&
            (!gps.hasValidReading || (gps as? CustomGPS)?.isTimedOut == true)
        ) {
            return Result.Err(CurrentLocationError.NoGPSSignal)
        }

        if (gps.location == Coordinate.zero) {
            return Result.Err(CurrentLocationError.LocationNotSet)
        }

        return Result.Ok(gps.location to Distance.meters(altimeter.altitude))
    }

    suspend fun getAverageWalkingSpeed(): Speed? {
        return averageWalkingSpeed.getOrPut { Optional.ofNullable(calculateAverageWalkingSpeed()) }.orElse(null)
    }

    private suspend fun calculateAverageWalkingSpeed(): Speed? {
        val paceCalculator = StepLengthPaceCalculator(userPrefs.pedometer.stepLength)
        val stepTrackerService = getAppService<StepTrackerService>()
        val pathService = getAppService<PathService>()
        val walkingSpeedCalculator = AverageWalkingSpeedCalculator(
            paceCalculator,
            stepTrackerService,
            pathService,
            SystemZonedDateTimeProvider(),
            userPrefs.pedometer.isEnabled
        )

        return walkingSpeedCalculator.getAverageWalkingSpeed()
    }

    enum class SensorRefreshPolicy {
        RefreshIfInvalid,
        Refresh,
        Cache
    }

    companion object {
        @SuppressLint("StaticFieldLeak")
        private var instance: SensorSubsystem? = null

        @Synchronized
        fun getInstance(context: Context): SensorSubsystem {
            if (instance == null) {
                instance = SensorSubsystem(context.applicationContext)
            }
            return instance!!
        }
    }
}

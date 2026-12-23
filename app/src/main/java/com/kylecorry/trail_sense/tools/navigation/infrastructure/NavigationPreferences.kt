package com.kylecorry.trail_sense.tools.navigation.infrastructure

import android.content.Context
import androidx.annotation.StringRes
import com.kylecorry.luna.text.toFloatCompat
import com.kylecorry.luna.text.toIntCompat
import com.kylecorry.andromeda.preferences.BooleanPreference
import com.kylecorry.andromeda.preferences.FloatPreference
import com.kylecorry.andromeda.preferences.StringEnumPreference
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.DistanceUnits
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.preferences.AlertModePreference
import com.kylecorry.trail_sense.tools.navigation.infrastructure.ICompassStylePreferences
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.shared.sensors.SensorService
import com.kylecorry.trail_sense.tools.navigation.domain.Destination
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import java.time.Duration

class NavigationPreferences(private val context: Context) : ICompassStylePreferences {

    private val cache by lazy { PreferencesSubsystem.getInstance(context).preferences }
    private val sensors by lazy { SensorService(context) }

    private val screenLockMode by StringEnumPreference(
        cache,
        context.getString(R.string.pref_navigation_lock_screen_mode),
        ScreenLockMode.entries.associateBy { it.id },
        ScreenLockMode.Never
    )

    val keepScreenUnlockedWhileNavigating: Boolean
        get() = screenLockMode != ScreenLockMode.Never

    val keepScreenUnlockedWhileOpen: Boolean
        get() = screenLockMode == ScreenLockMode.WhileOpen

    var showNavigationOptions by BooleanPreference(
        cache,
        context.getString(R.string.pref_show_navigation_options),
        true
    )

    var isBackgroundNavigationEnabled by BooleanPreference(
        cache,
        context.getString(R.string.pref_background_navigation_enabled),
        false
    )

    var backgroundNavigationInterval: Duration
        get() = cache.getDuration(context.getString(R.string.pref_background_navigation_interval))
            ?: Duration.ofMinutes(1)
        set(value) {
            cache.putDuration(context.getString(R.string.pref_background_navigation_interval), value)
        }

    val lowPowerModeDisablesBackgroundNavigation by BooleanPreference(
        cache,
        context.getString(R.string.pref_low_power_mode_background_navigation),
        false
    )

    var arrivedAlertMode by AlertModePreference(
        cache,
        context.getString(R.string.pref_navigation_arrived_alert),
        context.getString(R.string.pref_navigation_arrived_alert_use_alarm),
        enabledByDefault = true
    )

    var arrivalDistance: Distance
        get() = getDistance(R.string.pref_navigation_arrival_distance)
        set(value) = putDistance(R.string.pref_navigation_arrival_distance, value)

    var offTrackAlertMode by AlertModePreference(
        cache,
        context.getString(R.string.pref_navigation_off_track_alert),
        context.getString(R.string.pref_navigation_off_track_alert_use_alarm),
        enabledByDefault = false
    )

    var offTrackDistance: Distance
        get() = getDistance(R.string.pref_navigation_off_track_distance)
        set(value) = putDistance(R.string.pref_navigation_off_track_distance, value)

    override val useLinearCompass: Boolean
        get() = cache.getBoolean(context.getString(R.string.pref_show_linear_compass)) ?: true

    val showMultipleBeacons: Boolean
        get() = !sensors.hasCompass() || cache.getBoolean(context.getString(R.string.pref_display_multi_beacons)) ?: true

    val showNearbyBeaconsOnlyOnLinearCompass by BooleanPreference(
        cache,
        context.getString(R.string.pref_nearby_linear_only),
        false
    )

    val numberOfVisibleBeacons: Int
        get() {
            val raw = cache.getString(context.getString(R.string.pref_num_visible_beacons)) ?: "10"
            return raw.toIntOrNull() ?: 10
        }

    override val showDialTicksWhenNoCompass by BooleanPreference(
        cache,
        context.getString(R.string.pref_show_dial_ticks_when_no_compass),
        false
    )

    val showNavigationMenu by BooleanPreference(
        cache,
        context.getString(R.string.pref_navigation_show_menu),
        true
    )

    val showHiddenNearby by BooleanPreference(
        cache,
        context.getString(R.string.pref_navigation_show_hidden_nearby),
        false
    )

    val highDetailMode by BooleanPreference(
        cache,
        context.getString(R.string.pref_navigation_high_detail_mode),
        false
    )

    var maxBeaconDistance: Float
        get() {
            val raw =
                cache.getString(context.getString(R.string.pref_max_beacon_distance)) ?: "0.5"
            return Distance.kilometers(raw.toFloatCompat() ?: 0.5f)
                .meters()
                .value
                .coerceIn(1f, 25000000f)
        }
        set(value) {
            val meters = Distance.meters(value.coerceIn(1f, 25000000f))
            cache.putString(
                context.getString(R.string.pref_max_beacon_distance),
                meters.convertTo(DistanceUnits.Kilometers).value.toString()
            )
        }

    var radarCompassScale: Float by FloatPreference(
        cache,
        "cache_radar_compass_state_scale",
        2f
    )

    val leftButton: Int
        get() {
            val id = cache.getString(context.getString(R.string.pref_navigation_quick_action_left))
                ?.toIntCompat()
            return id ?: (Tools.PATHS.toInt() + Tools.TOOL_QUICK_ACTION_OFFSET)
        }

    val rightButton: Int
        get() {
            val id = cache.getString(context.getString(R.string.pref_navigation_quick_action_right))
                ?.toIntCompat()
            return id ?: (Tools.OFFLINE_MAPS.toInt() + Tools.TOOL_QUICK_ACTION_OFFSET)
        }

    var speedometerMode by StringEnumPreference(
        cache,
        context.getString(R.string.pref_navigation_speedometer_type),
        mapOf(
            "average" to SpeedometerMode.Backtrack,
            "instant_pedometer" to SpeedometerMode.CurrentPace,
            "average_pedometer" to SpeedometerMode.AveragePace,
            "instant" to SpeedometerMode.GPS
        ),
        SpeedometerMode.GPS
    )

    val drawDialBezel by BooleanPreference(
        cache,
        context.getString(R.string.pref_navigation_draw_compass_dial_bezel),
        false
    )

    val showAzimuthIndicator by BooleanPreference(
        cache,
        context.getString(R.string.pref_navigation_show_azimuth_indicator),
        true
    )

    var lockBearingToLocation by BooleanPreference(
        cache,
        context.getString(R.string.pref_lock_bearing_to_location),
        false
    )

    var bearingDistance: Distance
        get() {
            val raw = cache.getString(context.getString(R.string.pref_bearing_distance)) ?: "5.0"
            return Distance.meters(
                Distance.kilometers(raw.toFloatCompat() ?: 5.0f)
                    .meters()
                    .value
                    .coerceIn(1f, Destination.Bearing.maxBearingDistance.value)
            )
        }
        set(value) {
            val km = value.meters().value
                .coerceIn(1f, Destination.Bearing.maxBearingDistance.value)
                .let { Distance.meters(it).convertTo(DistanceUnits.Kilometers).value }
            cache.putString(
                context.getString(R.string.pref_bearing_distance),
                km.toString()
            )
        }

    private fun getDistance(@StringRes key: Int): Distance {
        return Distance.meters(cache.getFloat(context.getString(key)) ?: DEFAULT_ALERT_DISTANCE_METERS)
    }

    private fun putDistance(@StringRes key: Int, distance: Distance) {
        cache.putFloat(context.getString(key), distance.meters().value)
    }

    enum class ScreenLockMode(val id: String) {
        Never("never"),
        WhileNavigating("navigating"),
        WhileOpen("open")
    }

    enum class SpeedometerMode {
        Backtrack,
        GPS,
        CurrentPace,
        AveragePace
    }

    private companion object {
        const val DEFAULT_ALERT_DISTANCE_METERS = 50f
    }
}

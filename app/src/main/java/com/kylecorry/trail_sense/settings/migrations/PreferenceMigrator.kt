package com.kylecorry.trail_sense.settings.migrations

import android.content.Context
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.core.system.Screen
import com.kylecorry.andromeda.json.JsonConvert
import com.kylecorry.andromeda.preferences.IPreferences
import com.kylecorry.andromeda.preferences.getIntArray
import com.kylecorry.andromeda.preferences.putIntArray
import com.kylecorry.luna.text.toIntCompat
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.AppState
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.dem.colors.ElevationColorStrategy
import com.kylecorry.trail_sense.shared.dem.map_layers.AspectMapTileSource
import com.kylecorry.trail_sense.shared.dem.map_layers.ContourGeoJsonSource
import com.kylecorry.trail_sense.shared.dem.map_layers.ElevationMapTileSource
import com.kylecorry.trail_sense.shared.dem.map_layers.HillshadeMapTileSource
import com.kylecorry.trail_sense.shared.dem.map_layers.SlopeMapTileSource
import com.kylecorry.trail_sense.shared.logging.Logger
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.DefaultMapLayerDefinitions
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.MapLayerPreferenceRepo
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.shared.preferences.SessionStateSubsystem
import com.kylecorry.trail_sense.shared.sensors.altimeter.CachingAltimeterWrapper
import com.kylecorry.trail_sense.shared.sensors.compass.CompassSource
import com.kylecorry.trail_sense.shared.sensors.gps.GPSLocationSource
import com.kylecorry.trail_sense.shared.sensors.gps.modules.CacheGPSModule
import com.kylecorry.trail_sense.shared.sensors.gps.modules.GPSCacheData
import com.kylecorry.trail_sense.shared.sensors.providers.CompassProvider
import com.kylecorry.trail_sense.shared.withId
import com.kylecorry.trail_sense.tools.astronomy.infrastructure.AstronomyDailyWorker
import com.kylecorry.trail_sense.tools.beacons.map_layers.BeaconGeoJsonSource
import com.kylecorry.trail_sense.tools.field_guide.infrastructure.BuiltInFieldGuidePageMigrationWorker
import com.kylecorry.trail_sense.tools.map.MapToolRegistration
import com.kylecorry.trail_sense.tools.map.map_layers.BaseMapTileSource
import com.kylecorry.trail_sense.tools.map.map_layers.MyLocationGeoJsonSource
import com.kylecorry.trail_sense.tools.navigation.NavigationToolRegistration
import com.kylecorry.trail_sense.tools.navigation.infrastructure.Navigator
import com.kylecorry.trail_sense.tools.navigation.map_layers.NavigationGeoJsonSource
import com.kylecorry.trail_sense.tools.offline_maps.OfflineMapsToolRegistration
import com.kylecorry.trail_sense.tools.offline_maps.map_layers.PhotoMapTileSource
import com.kylecorry.trail_sense.tools.offline_maps.map_layers.TrailMapsTileSource
import com.kylecorry.trail_sense.tools.paths.map_layers.PathGeoJsonSource
import com.kylecorry.trail_sense.tools.signal_finder.map_layers.CellTowerGeoJsonSource
import com.kylecorry.trail_sense.tools.tides.map_layers.TideGeoJsonSource
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.SleepSound
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.WhiteNoiseService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Duration

class PreferenceMigrator private constructor() {

    private val lock = Any()

    @Suppress("TooGenericExceptionCaught")
    fun migrate(context: Context) {
        synchronized(lock) {
            val prefs = PreferencesSubsystem.getInstance(context).preferences
            val startVersion = prefs.getInt(VERSION_KEY) ?: 0
            if (startVersion < version) {
                getAppService<Logger>().info(TAG, "Migrating preferences from version $startVersion to $version")
            }
            migrate(prefs) { migration ->
                // WHY: A corrupted preference shouldn't stop the app from starting
                try {
                    migration.action(context, prefs)
                } catch (e: Exception) {
                    getAppService<Logger>().error(
                        TAG,
                        "Migration from ${migration.fromVersion} to ${migration.toVersion} failed",
                        e
                    )
                }
            }
        }
    }

    internal fun migrate(prefs: IPreferences, runMigration: (PreferenceMigration) -> Unit) {
        var currentVersion = prefs.getInt(VERSION_KEY) ?: 0

        AppState.isReturningUser = currentVersion > 0

        while (currentVersion < version) {
            val current = currentVersion
            val next = currentVersion + 1
            val migration =
                migrations.find { it.fromVersion == current && it.toVersion == next }
            migration?.let(runMigration)
            currentVersion++
            prefs.putInt(VERSION_KEY, currentVersion)
        }
    }

    companion object {
        private var instance: PreferenceMigrator? = null
        private val staticLock = Any()

        internal const val VERSION_KEY = "pref_version"
        private const val TAG = "PreferenceMigrator"

        internal const val LEGACY_LAST_KALMAN_VARIANCE = "last_kalman_variance"
        internal const val LEGACY_LAST_KALMAN_VELOCITY_VARIANCE = "last_kalman_velocity_variance"
        internal const val LEGACY_LAST_LATITUDE = "last_latitude_double"
        internal const val LEGACY_LAST_LONGITUDE = "last_longitude_double"
        internal const val LEGACY_LAST_ALTITUDE = "last_altitude"
        internal const val LEGACY_LAST_BEARING = "last_bearing"
        internal const val LEGACY_LAST_SPEED = "last_speed"
        internal const val LEGACY_LAST_UPDATE = "last_update"
        internal const val LEGACY_LAST_HORIZONTAL_ACCURACY = "last_horizontal_accuracy"
        internal const val LEGACY_LAST_VERTICAL_ACCURACY = "last_vertical_accuracy"
        internal const val LEGACY_AUTO_LOCATION = "pref_auto_location"

        internal const val version = 47
        internal val migrations = listOf(
            PreferenceMigration(0, 1) { _, prefs ->
                if (prefs.contains("pref_enable_experimental")) {
                    prefs.remove("pref_enable_experimental")
                    prefs.remove("pref_use_camera_features")
                }
            },
            PreferenceMigration(2, 3) { _, prefs ->
                prefs.remove("cache_pressure_setpoint")
                prefs.remove("cache_pressure_setpoint_altitude")
                prefs.remove("cache_pressure_setpoint_temperature")
                prefs.remove("cache_pressure_setpoint_time")
            },
            PreferenceMigration(3, 4) { context, prefs ->
                try {
                    val color = prefs.getInt(context.getString(R.string.pref_backtrack_path_color))
                        ?: return@PreferenceMigration
                    prefs.remove(context.getString(R.string.pref_backtrack_path_color))
                    prefs.putLong(
                        context.getString(R.string.pref_backtrack_path_color),
                        color.toLong()
                    )
                } catch (e: Exception) {
                    prefs.remove(context.getString(R.string.pref_backtrack_path_color))
                }
            },
            PreferenceMigration(4, 5) { _, prefs ->
                prefs.remove("pref_path_waypoint_style")
            },
            PreferenceMigration(5, 6) { _, prefs ->
                prefs.remove("pref_experimental_barometer_calibration")
                prefs.remove("pref_sea_level_require_dwell")
                prefs.remove("pref_barometer_altitude_change")
                prefs.remove("pref_sea_level_pressure_change_thresh")
                prefs.remove("pref_sea_level_use_rapid")
            },
            PreferenceMigration(6, 7) { context, prefs ->
                val distance = prefs.getFloat("odometer_distance")
                if (distance != null) {
                    val stepLength = UserPreferences(context).pedometer.stepLength.meters().value
                    if (stepLength > 0f) {
                        val steps = (distance / stepLength).toLong()
                        prefs.putLong("cache_steps", steps)
                    }
                }
                prefs.remove("odometer_distance")
                prefs.remove("last_odometer_location")
            },
            PreferenceMigration(7, 8) { context, _ ->
                val prefs = UserPreferences(context).ruler
                val currentScale = prefs.rulerScale
                if (currentScale == 1f || currentScale == 0f) {
                    return@PreferenceMigration
                }

                val dpi = Screen.dpi(context)
                val ydpi = Screen.ydpi(context)
                val adjustedDpi = dpi / currentScale
                prefs.rulerScale = ydpi / adjustedDpi
            },
            PreferenceMigration(8, 9) { context, prefs ->
                val userPrefs = UserPreferences(context)
                prefs.getString("pref_backtrack_frequency")?.toLongOrNull()?.let {
                    userPrefs.paths.backtrackRecordFrequency = Duration.ofMinutes(it)
                }
                prefs.getString("pref_weather_update_frequency")?.toLongOrNull()?.let {
                    userPrefs.weather.weatherUpdateFrequency = Duration.ofMinutes(it)
                }
            },
            PreferenceMigration(9, 10) { context, prefs ->
                if (prefs.getBoolean("pref_experimental_sea_level_calibration_v2") != true) {
                    val userPreferences = UserPreferences(context)
                    userPreferences.weather.pressureSmoothing = 15f
                }

                prefs.remove("pref_barometer_altitude_outlier")
                prefs.remove("pref_barometer_altitude_smoothing")
                prefs.remove("pref_experimental_sea_level_calibration_v2")
            },
            PreferenceMigration(10, 11) { _, prefs ->
                val date = prefs.getLocalDate("pref_astronomy_alerts_last_run_date")
                if (date != null) {
                    prefs.putLocalDate(
                        "pref_andromeda_daily_worker_last_run_date_${AstronomyDailyWorker.UNIQUE_ID}",
                        date
                    )
                }
                prefs.remove("pref_astronomy_alerts_last_run_date")
            },
            PreferenceMigration(11, 12) { _, prefs ->
                val elevation = prefs.getFloat(LEGACY_LAST_ALTITUDE)
                if (elevation != null) {
                    prefs.putFloat(CachingAltimeterWrapper.LAST_ALTITUDE_KEY, elevation)
                }
            },
            PreferenceMigration(12, 13) { context, _ ->
                val userPrefs = UserPreferences(context)
                userPrefs.thermometer.resetThermometerCalibration()
            },
            PreferenceMigration(13, 14) { context, prefs ->
                val userPrefs = UserPreferences(context)
                val wasLegacyCompass = prefs.getBoolean("pref_use_legacy_compass_2") ?: false
                val sources = CompassProvider.getAvailableSources(context)
                if (wasLegacyCompass) {
                    userPrefs.compass.source = CompassSource.Orientation
                } else if (sources.contains(CompassSource.RotationVector)) {
                    // WHY: The rotation vector is accurate, so it doesn't need smoothing
                    userPrefs.compass.compassSmoothing = 1
                }
                userPrefs.compass.source = sources.firstOrNull() ?: CompassSource.CustomMagnetometer
                prefs.remove("pref_use_legacy_compass_2")
            },
            PreferenceMigration(14, 15) { context, _ ->
                val userPrefs = UserPreferences(context)

                // WHY: Reading the preferences persists their defaults
                userPrefs.use24HourTime
                userPrefs.distanceUnits
                userPrefs.weightUnits
                userPrefs.pressureUnits
                userPrefs.temperatureUnits
            },
            PreferenceMigration(15, 16) { context, prefs ->
                if (prefs.getBoolean("cache_dialog_tool_cliff_height") != null) {
                    // WHY: A cached cliff height dialog means the user already used the tool
                    val userPrefs = UserPreferences(context)
                    userPrefs.isCliffHeightEnabled = true
                }
            },
            PreferenceMigration(16, 17) { context, prefs ->
                val individualQuickActionPrefs = listOf(
                    context.getString(R.string.pref_navigation_quick_action_left),
                    context.getString(R.string.pref_navigation_quick_action_right),
                    context.getString(R.string.pref_astronomy_quick_action_left),
                    context.getString(R.string.pref_astronomy_quick_action_right),
                    context.getString(R.string.pref_weather_quick_action_left),
                    context.getString(R.string.pref_weather_quick_action_right),
                )
                val toolQuickActionPrefs = context.getString(R.string.pref_tool_quick_actions)

                val replacementMap = mapOf(
                    7 to Tools.OFFLINE_MAPS.toInt() + Tools.TOOL_QUICK_ACTION_OFFSET,
                    0 to Tools.PATHS.toInt() + Tools.TOOL_QUICK_ACTION_OFFSET,
                    12 to Tools.CLIMATE.toInt() + Tools.TOOL_QUICK_ACTION_OFFSET,
                    3 to Tools.TEMPERATURE_ESTIMATION.toInt() + Tools.TOOL_QUICK_ACTION_OFFSET,
                    2 to Tools.CLOUDS.toInt() + Tools.TOOL_QUICK_ACTION_OFFSET,
                    11 to Tools.LIGHTNING_STRIKE_DISTANCE.toInt() + Tools.TOOL_QUICK_ACTION_OFFSET
                )

                for (pref in individualQuickActionPrefs) {
                    val tool = prefs.getString(pref)?.toIntCompat()
                    if (tool != null) {
                        val replacement = replacementMap[tool]
                        if (replacement != null) {
                            prefs.putString(pref, replacement.toString())
                        }
                    }
                }

                val toolQuickActions = prefs.getIntArray(toolQuickActionPrefs)
                if (toolQuickActions != null) {
                    val newToolQuickActions = toolQuickActions.mapNotNull {
                        if (it in replacementMap) {
                            replacementMap[it]
                        } else {
                            it
                        }
                    }
                    prefs.putIntArray(toolQuickActionPrefs, newToolQuickActions)
                }
            },
            PreferenceMigration(17, 18) { context, prefs ->
                // WHY: Returning users keep the map layer off so the change isn't disruptive
                val key = "pref_navigation_map_layer_enabled"
                prefs.putBoolean(key, !AppState.isReturningUser)
            },
            PreferenceMigration(18, 19) { context, prefs ->
                val mapIds = listOf("navigation", "map", "photo_maps")
                for (mapId in mapIds) {
                    if (prefs.getBoolean("pref_${mapId}_contour_layer_color_with_elevation") == true) {
                        prefs.putString(
                            "pref_${mapId}_contour_layer_color",
                            ElevationColorStrategy.Vibrant.id.toString()
                        )
                    }
                }
            },
            PreferenceMigration(19, 20) { context, prefs ->
                val bearing = prefs.getFloat("last_dest_bearing")
                prefs.remove("last_dest_bearing")
                if (bearing != null) {
                    val scope = CoroutineScope(Dispatchers.IO)
                    scope.launch {
                        val navigator = Navigator.getInstance(context)
                        navigator.navigateToBearing(bearing)
                    }
                }
            },
            PreferenceMigration(20, 21) { context, prefs ->

                val disabledByDefault = listOf(
                    "pref_photo_maps_elevation_layer_enabled",
                    "pref_navigation_elevation_layer_enabled",
                    "pref_photo_maps_hillshade_layer_enabled",
                    "pref_navigation_hillshade_layer_enabled",
                    "pref_photo_maps_contour_layer_enabled",
                    "pref_navigation_contour_layer_enabled",
                    "pref_photo_maps_base_map_layer_enabled",
                    "pref_navigation_base_map_layer_enabled",
                    "pref_map_cell_tower_layer_enabled",
                    "pref_photo_maps_cell_tower_layer_enabled",
                    "pref_navigation_cell_tower_layer_enabled",
                    "pref_navigation_navigation_layer_enabled",
                )

                for (key in disabledByDefault) {
                    if (!prefs.contains(key)) {
                        prefs.putBoolean(key, false)
                    }
                }

                val halfOpacityByDefault = listOf(
                    "pref_map_elevation_layer_opacity",
                    "pref_photo_maps_elevation_layer_opacity",
                    "pref_navigation_elevation_layer_opacity",
                    "pref_map_hillshade_layer_opacity",
                    "pref_photo_maps_hillshade_layer_opacity",
                    "pref_navigation_hillshade_layer_opacity",
                    "pref_map_contour_layer_opacity",
                    "pref_photo_maps_contour_layer_opacity",
                    "pref_navigation_contour_layer_opacity",
                    "pref_navigation_map_layer_opacity",
                )

                for (key in halfOpacityByDefault) {
                    if (!prefs.contains(key)) {
                        prefs.putInt(key, 50)
                    }
                }
            },
            PreferenceMigration(21, 22) { _, prefs ->
                val disabledByDefault = listOf(
                    "pref_map_slope_layer_enabled",
                    "pref_photo_maps_slope_layer_enabled",
                    "pref_navigation_slope_layer_enabled"
                )

                for (key in disabledByDefault) {
                    if (!prefs.contains(key)) {
                        prefs.putBoolean(key, false)
                    }
                }
            },
            PreferenceMigration(22, 23) { _, prefs ->
                val disabledByDefault = listOf(
                    "pref_map_aspect_layer_enabled",
                    "pref_photo_maps_aspect_layer_enabled",
                    "pref_navigation_aspect_layer_enabled"
                )

                for (key in disabledByDefault) {
                    if (!prefs.contains(key)) {
                        prefs.putBoolean(key, false)
                    }
                }
            },
            PreferenceMigration(23, 24) { _, prefs ->
                val repo = DependencyRegistry.get<MapLayerPreferenceRepo>()
                val allLayers = listOf(
                    BaseMapTileSource.SOURCE_ID,
                    ElevationMapTileSource.SOURCE_ID,
                    HillshadeMapTileSource.SOURCE_ID,
                    AspectMapTileSource.SOURCE_ID,
                    SlopeMapTileSource.SOURCE_ID,
                    PhotoMapTileSource.SOURCE_ID,
                    ContourGeoJsonSource.SOURCE_ID,
                    NavigationGeoJsonSource.SOURCE_ID,
                    CellTowerGeoJsonSource.SOURCE_ID,
                    TideGeoJsonSource.SOURCE_ID,
                    PathGeoJsonSource.SOURCE_ID,
                    BeaconGeoJsonSource.SOURCE_ID,
                    MyLocationGeoJsonSource.SOURCE_ID,
                )

                repo.setActiveLayerIds(
                    "navigation", allLayers.filter {
                        isMapLayerEnabled(prefs, "navigation", it)
                    }
                )

                repo.setActiveLayerIds(
                    "map", allLayers.filter {
                        isMapLayerEnabled(prefs, "map", it)
                    }
                )

                repo.setActiveLayerIds(
                    "photo_maps", allLayers.filter {
                        it == PhotoMapTileSource.SOURCE_ID || isMapLayerEnabled(
                            prefs,
                            "photo_maps",
                            it
                        )
                    }
                )
            },
            PreferenceMigration(24, 25) { context, prefs ->
                val viewDistanceKey = "pref_navigation_view_distance"
                val nearbyDistanceKey = context.getString(R.string.pref_max_beacon_distance)
                val nearbyDistance = prefs.getString(nearbyDistanceKey)
                if (nearbyDistance != null) {
                    prefs.putString(viewDistanceKey, nearbyDistance)
                }
                val linearOnlyKey = context.getString(R.string.pref_nearby_linear_only)
                val nearbyRadarKey = context.getString(R.string.pref_nearby_radar)
                val wasNearbyRadarEnabled = prefs.getBoolean(nearbyRadarKey) ?: true
                if (wasNearbyRadarEnabled) {
                    prefs.putBoolean(linearOnlyKey, true)
                }
            },
            PreferenceMigration(25, 26) { context, prefs ->
                val viewDistanceKey = "pref_navigation_view_distance"
                val distanceKm = prefs.getString(viewDistanceKey)?.toFloatOrNull()
                if (distanceKm != null) {
                    val metrics = context.resources.displayMetrics
                    val density = metrics.density
                    // WHY: Matches RadarCompassView's compass size: width - 2*dp(24) - 2*dp(2)
                    val compassSize = metrics.widthPixels - (2 * 24 + 2 * 2) * density
                    if (compassSize > 0f) {
                        val resolutionPixels = (distanceKm * 1000f) / (compassSize / 2f)
                        if (resolutionPixels > 0f) {
                            prefs.putFloat("cache_radar_compass_state_scale", resolutionPixels)
                        }
                    }
                }
                prefs.remove(viewDistanceKey)
            },
            PreferenceMigration(26, 27) { context, prefs ->
                val repo = getAppService<MapLayerPreferenceRepo>()
                val idealOrdering = listOf(
                    BaseMapTileSource.SOURCE_ID,
                    ElevationMapTileSource.SOURCE_ID,
                    TrailMapsTileSource.SOURCE_ID,
                    HillshadeMapTileSource.SOURCE_ID,
                    AspectMapTileSource.SOURCE_ID,
                    SlopeMapTileSource.SOURCE_ID,
                    PhotoMapTileSource.SOURCE_ID,
                    ContourGeoJsonSource.SOURCE_ID,
                    NavigationGeoJsonSource.SOURCE_ID,
                    CellTowerGeoJsonSource.SOURCE_ID,
                    TideGeoJsonSource.SOURCE_ID,
                    PathGeoJsonSource.SOURCE_ID,
                    BeaconGeoJsonSource.SOURCE_ID,
                    MyLocationGeoJsonSource.SOURCE_ID,
                )

                val mapIds = listOf(
                    NavigationToolRegistration.MAP_ID,
                    MapToolRegistration.MAP_ID
                )

                for (mapId in mapIds) {
                    repo.addLayerInBestPosition(
                        mapId,
                        TrailMapsTileSource.SOURCE_ID,
                        idealOrdering
                    )
                }

                val navigationOfflineMapOpacityKey =
                    "pref_${NavigationToolRegistration.MAP_ID}_${TrailMapsTileSource.SOURCE_ID}_layer_opacity"
                if (!prefs.contains(navigationOfflineMapOpacityKey)) {
                    prefs.putInt(navigationOfflineMapOpacityKey, 50)
                }
            },
            PreferenceMigration(27, 28) { context, prefs ->
                if (AppState.isReturningUser) {
                    prefs.putBoolean(context.getString(R.string.pref_use_bottom_navigation_labels), false)
                }

            },
            PreferenceMigration(28, 29) { context, _ ->
                PedometerPreferenceMigrationWorker.start(context)
            },
            PreferenceMigration(29, 30) { context, prefs ->
                val key = context.getString(R.string.pref_odometer_reset_daily)
                if (AppState.isReturningUser && !prefs.contains(key)) {
                    prefs.putBoolean(key, false)
                }
            },
            PreferenceMigration(30, 31) { _, prefs ->
                val legacyKeys = listOf(
                    LEGACY_LAST_KALMAN_VARIANCE,
                    LEGACY_LAST_KALMAN_VELOCITY_VARIANCE,
                    LEGACY_LAST_LATITUDE,
                    LEGACY_LAST_LONGITUDE,
                    LEGACY_LAST_ALTITUDE,
                    LEGACY_LAST_BEARING,
                    LEGACY_LAST_SPEED,
                    LEGACY_LAST_UPDATE,
                    LEGACY_LAST_HORIZONTAL_ACCURACY,
                    LEGACY_LAST_VERTICAL_ACCURACY
                )

                if (legacyKeys.any(prefs::contains)) {
                    val cached = GPSCacheData(
                        latitude = prefs.getDouble(LEGACY_LAST_LATITUDE) ?: 0.0,
                        longitude = prefs.getDouble(LEGACY_LAST_LONGITUDE) ?: 0.0,
                        altitude = prefs.getFloat(LEGACY_LAST_ALTITUDE) ?: 0f,
                        bearing = prefs.getFloat(LEGACY_LAST_BEARING)
                            ?.takeIf { it.isFinite() },
                        speed = prefs.getFloat(LEGACY_LAST_SPEED) ?: 0f,
                        updateTimeMillis = prefs.getLong(LEGACY_LAST_UPDATE) ?: 0L,
                        horizontalAccuracy = prefs.getFloat(LEGACY_LAST_HORIZONTAL_ACCURACY),
                        verticalAccuracy = prefs.getFloat(LEGACY_LAST_VERTICAL_ACCURACY)
                    )
                    prefs.putString(CacheGPSModule.LAST_GPS, JsonConvert.toJson(cached))
                }

                legacyKeys.forEach(prefs::remove)
            },
            PreferenceMigration(32, 33) { _, prefs ->
                val smoothingKey = "pref_gps_smoothing"
                val legacyKey = "pref_use_filtered_gps"
                if (!prefs.contains(smoothingKey)) {
                    val smoothing = if (prefs.getBoolean(legacyKey) == true) 50 else 0
                    prefs.putInt(smoothingKey, smoothing)
                }
                prefs.remove(legacyKey)
            },
            PreferenceMigration(33, 34) { _, prefs ->
                prefs.remove("pref_filter_location_readings")
                prefs.remove("pref_require_satellites")
            },
            PreferenceMigration(34, 35) { context, prefs ->
                val backtrackEnabledKey = context.getString(R.string.pref_backtrack_enabled)
                val backtrackFrequencyKey = context.getString(R.string.pref_backtrack_frequency)
                // WHY: Users who enabled backtrack before keep the original 15 minute default so they aren't surprised
                if (prefs.contains(backtrackEnabledKey) && !prefs.contains(backtrackFrequencyKey)) {
                    prefs.putDuration(backtrackFrequencyKey, Duration.ofMinutes(15))
                }
            },
            PreferenceMigration(35, 36) { context, prefs ->
                val weatherMonitorEnabledKey = context.getString(R.string.pref_monitor_weather)
                val weatherFrequencyKey = context.getString(R.string.pref_weather_update_frequency)
                // WHY: Users who enabled the weather monitor before keep the original 15 minute default so they aren't surprised
                if (prefs.contains(weatherMonitorEnabledKey) && !prefs.contains(weatherFrequencyKey)) {
                    prefs.putDuration(weatherFrequencyKey, Duration.ofMinutes(15))
                }
            },
            PreferenceMigration(36, 37) { context, prefs ->
                val autoLocation = prefs.getBoolean(LEGACY_AUTO_LOCATION) ?: return@PreferenceMigration
                val source = if (autoLocation) GPSLocationSource.GPS else GPSLocationSource.Manual
                prefs.putString(context.getString(R.string.pref_location_source), source.id)
                prefs.remove(LEGACY_AUTO_LOCATION)
            },
            PreferenceMigration(37, 38) { _, prefs ->
                val repo = getAppService<MapLayerPreferenceRepo>()
                val idealOrdering = listOf(
                    BaseMapTileSource.SOURCE_ID,
                    ElevationMapTileSource.SOURCE_ID,
                    TrailMapsTileSource.SOURCE_ID,
                    HillshadeMapTileSource.SOURCE_ID,
                    AspectMapTileSource.SOURCE_ID,
                    SlopeMapTileSource.SOURCE_ID,
                    PhotoMapTileSource.SOURCE_ID,
                    ContourGeoJsonSource.SOURCE_ID,
                    CellTowerGeoJsonSource.SOURCE_ID,
                    TideGeoJsonSource.SOURCE_ID,
                    PathGeoJsonSource.SOURCE_ID,
                    NavigationGeoJsonSource.SOURCE_ID,
                    BeaconGeoJsonSource.SOURCE_ID,
                    MyLocationGeoJsonSource.SOURCE_ID
                )

                val mapIds = listOf(
                    NavigationToolRegistration.MAP_ID,
                    MapToolRegistration.MAP_ID,
                    OfflineMapsToolRegistration.PHOTO_MAPS_ID
                )
                for (mapId in mapIds) {
                    val layers = repo.getActiveLayerIds(mapId)
                    if (NavigationGeoJsonSource.SOURCE_ID in layers) {
                        if (AppState.isReturningUser) {
                            continue
                        }
                        repo.setActiveLayerIds(
                            mapId,
                            layers.filter { it != NavigationGeoJsonSource.SOURCE_ID }
                        )
                    }
                    repo.addLayerInBestPosition(
                        mapId,
                        NavigationGeoJsonSource.SOURCE_ID,
                        idealOrdering
                    )
                    prefs.remove(
                        MapLayerPreferenceRepo.getPreferenceKey(
                            mapId,
                            NavigationGeoJsonSource.SOURCE_ID,
                            DefaultMapLayerDefinitions.ENABLED
                        )
                    )
                }
            },
            PreferenceMigration(38, 39) { context, prefs ->
                val showWhileNavigatingKey = "pref_navigation_show_on_lock_screen"
                val showWhileOpenKey = "pref_navigation_keep_unlocked"
                val modeKey = context.getString(R.string.pref_navigation_lock_screen_mode)
                // WHY: Showing while open also covers navigating, so it takes priority
                val mode = when {
                    prefs.getBoolean(showWhileOpenKey) == true -> "open"
                    prefs.getBoolean(showWhileNavigatingKey) == true -> "navigating"
                    else -> null
                }
                if (mode != null) {
                    prefs.putString(modeKey, mode)
                }
                prefs.remove(showWhileNavigatingKey)
                prefs.remove(showWhileOpenKey)
            },
            PreferenceMigration(39, 40) { context, prefs ->
                val sessionState = SessionStateSubsystem.getInstance(context).preferences
                prefs.getLong(Navigator.BEACON_DESTINATION_ID_KEY)?.let {
                    sessionState.putLong(Navigator.BEACON_DESTINATION_ID_KEY, it)
                }
                prefs.remove(Navigator.BEACON_DESTINATION_ID_KEY)
            },
            PreferenceMigration(40, 41) { context, prefs ->
                val key = context.getString(R.string.pref_barometer_pressure_smoothing)
                if (prefs.getInt(key) != 0) {
                    prefs.remove(key)
                }
            },
            PreferenceMigration(41, 42) { context, prefs ->
                val key = context.getString(R.string.pref_pressure_history)
                // WHY: The pressure chart no longer offers 4 hours, so the closest option replaces it
                if (prefs.getString(key) == "4") {
                    prefs.putString(key, "6")
                }
            },
            PreferenceMigration(42, 43) { context, prefs ->
                prefs.remove("pref_field_guide_hidden_pages")
                if (AppState.isReturningUser) {
                    BuiltInFieldGuidePageMigrationWorker.start(context)
                }
            },
            PreferenceMigration(43, 44) { _, prefs ->
                val key = "cache_sleep_sound_id"
                val insects = listOf(SleepSound.LowInsects, SleepSound.HighInsects)
                // WHY: 4 and 5 were crickets with and without chirping, and both had a background of insects
                val sounds = when (val id = prefs.getLong(key)) {
                    null -> emptyList()
                    4L -> listOf(SleepSound.Crickets) + insects
                    5L -> insects
                    else -> listOfNotNull(SleepSound.entries.withId(id))
                }
                if (sounds.isNotEmpty()) {
                    WhiteNoiseService.setSelectedSounds(prefs, sounds)
                }
                prefs.remove(key)
            },
            PreferenceMigration(44, 45) { context, prefs ->
                // WHY: Both quick action panels used to display the saved IDs in ascending order.
                val key = context.getString(R.string.pref_tool_quick_actions)
                val actions = prefs.getIntArray(key) ?: return@PreferenceMigration
                prefs.putIntArray(key, actions.sorted())
            },
            PreferenceMigration(45, 46) { context, prefs ->
                // WHY: Returning users keep the previous default of showing the last selected tide
                val key = context.getString(R.string.pref_show_nearest_tide)
                if (AppState.isReturningUser && !prefs.contains(key)) {
                    prefs.putBoolean(key, false)
                }
            },
            PreferenceMigration(46, 47) { context, prefs ->
                val key = context.getString(R.string.pref_daily_weather_notification)
                if (AppState.isReturningUser && !prefs.contains(key)) {
                    prefs.putBoolean(key, true)
                }
            }
        )

        fun getInstance(): PreferenceMigrator {
            return synchronized(staticLock) {
                if (instance == null) {
                    instance = PreferenceMigrator()
                }
                instance!!
            }
        }

        private fun isMapLayerEnabled(
            prefs: IPreferences,
            mapId: String,
            layerId: String
        ): Boolean {
            val key = "pref_${mapId}_${layerId}_layer_enabled"
            return prefs.getBoolean(key) ?: true
        }

    }

}

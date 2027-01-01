package com.kylecorry.trail_sense.settings.migrations

import android.content.Context
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.json.JsonConvert
import com.kylecorry.andromeda.preferences.getIntArray
import com.kylecorry.andromeda.preferences.putIntArray
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.AppState
import com.kylecorry.trail_sense.shared.dem.colors.ElevationColorStrategy
import com.kylecorry.trail_sense.shared.dem.map_layers.ElevationMapTileSource
import com.kylecorry.trail_sense.shared.dem.map_layers.HillshadeMapTileSource
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.DefaultMapLayerDefinitions
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.MapLayerPreferenceRepo
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.shared.sensors.altimeter.CachingAltimeterWrapper
import com.kylecorry.trail_sense.shared.sensors.gps.GPSLocationSource
import com.kylecorry.trail_sense.shared.sensors.gps.modules.CacheGPSModule
import com.kylecorry.trail_sense.shared.sensors.gps.modules.GPSCacheData
import com.kylecorry.trail_sense.tools.astronomy.infrastructure.AstronomyDailyWorker
import com.kylecorry.trail_sense.tools.beacons.map_layers.BeaconGeoJsonSource
import com.kylecorry.trail_sense.tools.map.MapToolRegistration
import com.kylecorry.trail_sense.tools.map.map_layers.BaseMapTileSource
import com.kylecorry.trail_sense.tools.navigation.NavigationToolRegistration
import com.kylecorry.trail_sense.tools.navigation.map_layers.NavigationGeoJsonSource
import com.kylecorry.trail_sense.tools.offline_maps.OfflineMapsToolRegistration
import com.kylecorry.trail_sense.tools.offline_maps.map_layers.TrailMapsTileSource
import com.kylecorry.trail_sense.tools.paths.map_layers.PathGeoJsonSource
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.time.Duration
import java.time.LocalDate

class PreferenceMigratorTest {

    private val migrator = PreferenceMigrator.getInstance()
    private val prefs = InMemoryPreferences()
    private val context = mock<Context> {
        on { getString(any()) } doAnswer { "key_${it.arguments[0]}" }
    }
    private val mapIds = listOf(
        NavigationToolRegistration.MAP_ID,
        MapToolRegistration.MAP_ID,
        OfflineMapsToolRegistration.PHOTO_MAPS_ID
    )

    @AfterEach
    fun tearDown() {
        AppState.isReturningUser = false
    }

    @Test
    fun `migration 0 to 1 removes experimental preferences`() {
        prefs.putBoolean("pref_enable_experimental", true)
        prefs.putBoolean("pref_use_camera_features", true)

        migrate(0)

        assertFalse(prefs.contains("pref_enable_experimental"))
        assertFalse(prefs.contains("pref_use_camera_features"))
    }

    @Test
    fun `migration 0 to 1 keeps camera features when experimental was never set`() {
        prefs.putBoolean("pref_use_camera_features", true)

        migrate(0)

        assertTrue(prefs.contains("pref_use_camera_features"))
    }

    @Test
    fun `migration 2 to 3 removes the pressure setpoint cache`() {
        val keys = listOf(
            "cache_pressure_setpoint",
            "cache_pressure_setpoint_altitude",
            "cache_pressure_setpoint_temperature",
            "cache_pressure_setpoint_time"
        )
        keys.forEach { prefs.putFloat(it, 1f) }

        migrate(2)

        keys.forEach { assertFalse(prefs.contains(it), it) }
    }

    @Test
    fun `migration 3 to 4 converts the path color to a long`() {
        val key = context.getString(R.string.pref_backtrack_path_color)
        prefs.putInt(key, 12345)

        migrate(3)

        assertEquals(12345L, prefs.getLong(key))
    }

    @Test
    fun `migration 4 to 5 removes the waypoint style`() {
        prefs.putString("pref_path_waypoint_style", "dot")

        migrate(4)

        assertFalse(prefs.contains("pref_path_waypoint_style"))
    }

    @Test
    fun `migration 5 to 6 removes the experimental barometer preferences`() {
        val keys = listOf(
            "pref_experimental_barometer_calibration",
            "pref_sea_level_require_dwell",
            "pref_barometer_altitude_change",
            "pref_sea_level_pressure_change_thresh",
            "pref_sea_level_use_rapid"
        )
        keys.forEach { prefs.putString(it, "1") }

        migrate(5)

        keys.forEach { assertFalse(prefs.contains(it), it) }
    }

    @Test
    fun `migration 10 to 11 moves the astronomy alert run date`() {
        val date = LocalDate.of(2024, 1, 2)
        prefs.putLocalDate("pref_astronomy_alerts_last_run_date", date)

        migrate(10)

        assertEquals(
            date,
            prefs.getLocalDate(
                "pref_andromeda_daily_worker_last_run_date_${AstronomyDailyWorker.UNIQUE_ID}"
            )
        )
        assertFalse(prefs.contains("pref_astronomy_alerts_last_run_date"))
    }

    @Test
    fun `migration 11 to 12 moves the last altitude to the altimeter cache`() {
        prefs.putFloat(PreferenceMigrator.LEGACY_LAST_ALTITUDE, 123f)

        migrate(11)

        assertEquals(123f, prefs.getFloat(CachingAltimeterWrapper.LAST_ALTITUDE_KEY)!!, 0.0001f)
    }

    @Test
    fun `migration 16 to 17 replaces the old tool quick actions`() {
        val leftKey = context.getString(R.string.pref_navigation_quick_action_left)
        val arrayKey = context.getString(R.string.pref_tool_quick_actions)
        prefs.putString(leftKey, "7")
        prefs.putIntArray(arrayKey, listOf(0, 99))

        migrate(16)

        val offlineMaps = Tools.OFFLINE_MAPS.toInt() + Tools.TOOL_QUICK_ACTION_OFFSET
        val paths = Tools.PATHS.toInt() + Tools.TOOL_QUICK_ACTION_OFFSET
        assertEquals(offlineMaps.toString(), prefs.getString(leftKey))
        // 99 is not a legacy tool action, so it is left as-is
        assertEquals(listOf(paths, 99), prefs.getIntArray(arrayKey))
    }

    @Test
    fun `migration 17 to 18 disables the map layer for returning users only`() {
        AppState.isReturningUser = true
        migrate(17)
        assertEquals(false, prefs.getBoolean("pref_navigation_map_layer_enabled"))

        AppState.isReturningUser = false
        migrate(17)
        assertEquals(true, prefs.getBoolean("pref_navigation_map_layer_enabled"))
    }

    @Test
    fun `migration 18 to 19 moves contour elevation coloring to the color strategy`() {
        prefs.putBoolean("pref_navigation_contour_layer_color_with_elevation", true)
        prefs.putBoolean("pref_map_contour_layer_color_with_elevation", false)

        migrate(18)

        assertEquals(
            ElevationColorStrategy.Vibrant.id.toString(),
            prefs.getString("pref_navigation_contour_layer_color")
        )
        assertNull(prefs.getString("pref_map_contour_layer_color"))
    }

    @Test
    fun `migration 20 to 21 disables new layers without overriding choices`() {
        prefs.putBoolean("pref_navigation_elevation_layer_enabled", true)

        migrate(20)

        assertEquals(true, prefs.getBoolean("pref_navigation_elevation_layer_enabled"))
        assertEquals(false, prefs.getBoolean("pref_navigation_hillshade_layer_enabled"))
        assertEquals(50, prefs.getInt("pref_navigation_elevation_layer_opacity"))
    }

    @Test
    fun `migration 21 to 22 disables the slope layers by default`() {
        prefs.putBoolean("pref_map_slope_layer_enabled", true)

        migrate(21)

        assertEquals(true, prefs.getBoolean("pref_map_slope_layer_enabled"))
        assertEquals(false, prefs.getBoolean("pref_navigation_slope_layer_enabled"))
        assertEquals(false, prefs.getBoolean("pref_photo_maps_slope_layer_enabled"))
    }

    @Test
    fun `migration 22 to 23Disables the aspect layers by default`() {
        prefs.putBoolean("pref_map_aspect_layer_enabled", true)

        migrate(22)

        assertEquals(true, prefs.getBoolean("pref_map_aspect_layer_enabled"))
        assertEquals(false, prefs.getBoolean("pref_navigation_aspect_layer_enabled"))
        assertEquals(false, prefs.getBoolean("pref_photo_maps_aspect_layer_enabled"))
    }

    @Test
    fun `migration 23 to 24 moves enabled layers into the layer repo`() {
        val repo = createMapLayerRepo()
        prefs.putBoolean("pref_navigation_hillshade_layer_enabled", false)

        migrate(23)

        val active = repo.getActiveLayerIds("navigation")
        assertTrue(active.contains(BaseMapTileSource.SOURCE_ID))
        assertFalse(active.contains(HillshadeMapTileSource.SOURCE_ID))
    }

    @Test
    fun `migration 24 to 25 moves the nearby distance to the view distance`() {
        prefs.putString(context.getString(R.string.pref_max_beacon_distance), "5000")

        migrate(24)

        assertEquals("5000", prefs.getString("pref_navigation_view_distance"))
        assertEquals(true, prefs.getBoolean(context.getString(R.string.pref_nearby_linear_only)))
    }

    @Test
    fun `migration 26 to 27 adds offline maps below elevation`() {
        val repo = createMapLayerRepo()
        val mapId = NavigationToolRegistration.MAP_ID
        repo.setActiveLayerIds(
            mapId,
            listOf(
                BaseMapTileSource.SOURCE_ID,
                ElevationMapTileSource.SOURCE_ID,
                HillshadeMapTileSource.SOURCE_ID
            )
        )
        repo.setActiveLayerIds(MapToolRegistration.MAP_ID, listOf(BaseMapTileSource.SOURCE_ID))

        migrate(26)

        val active = repo.getActiveLayerIds(mapId)
        assertTrue(active.contains(TrailMapsTileSource.SOURCE_ID))
        assertTrue(
            active.indexOf(TrailMapsTileSource.SOURCE_ID) >
                    active.indexOf(ElevationMapTileSource.SOURCE_ID),
            "Offline maps must sit above elevation: $active"
        )
        assertTrue(
            repo.getActiveLayerIds(MapToolRegistration.MAP_ID)
                .contains(TrailMapsTileSource.SOURCE_ID)
        )
        assertEquals(
            50,
            prefs.getInt("pref_${mapId}_${TrailMapsTileSource.SOURCE_ID}_layer_opacity")
        )
    }

    @Test
    fun `migration 27 to 28 hides navigation labels for returning users only`() {
        val key = context.getString(R.string.pref_use_bottom_navigation_labels)

        AppState.isReturningUser = false
        migrate(27)
        assertFalse(prefs.contains(key))

        AppState.isReturningUser = true
        migrate(27)
        assertEquals(false, prefs.getBoolean(key))
    }

    @Test
    fun `migration 29 to 30 opts returning users out of the daily odometer reset`() {
        val key = context.getString(R.string.pref_odometer_reset_daily)
        AppState.isReturningUser = true

        migrate(29)

        assertEquals(false, prefs.getBoolean(key))
    }

    @Test
    fun `migration 29 to 30 leaves new users on the default`() {
        val key = context.getString(R.string.pref_odometer_reset_daily)
        AppState.isReturningUser = false

        migrate(29)

        assertFalse(prefs.contains(key))
    }

    @Test
    fun `migration 29 to 30 does not override an explicit choice`() {
        val key = context.getString(R.string.pref_odometer_reset_daily)
        AppState.isReturningUser = true
        prefs.putBoolean(key, true)

        migrate(29)

        assertEquals(true, prefs.getBoolean(key))
    }

    @Test
    fun `migration 30 to 31 combines the GPS cache into one JSON preference`() {
        prefs.putDouble(PreferenceMigrator.LEGACY_LAST_KALMAN_VARIANCE, 3.123456789)
        prefs.putDouble(PreferenceMigrator.LEGACY_LAST_KALMAN_VELOCITY_VARIANCE, 0.25)
        prefs.putDouble(PreferenceMigrator.LEGACY_LAST_LATITUDE, 42.0)
        prefs.putDouble(PreferenceMigrator.LEGACY_LAST_LONGITUDE, -72.0)
        prefs.putFloat(PreferenceMigrator.LEGACY_LAST_ALTITUDE, 123f)
        prefs.putFloat(PreferenceMigrator.LEGACY_LAST_BEARING, 90f)
        prefs.putFloat(PreferenceMigrator.LEGACY_LAST_SPEED, 3f)
        prefs.putLong(PreferenceMigrator.LEGACY_LAST_UPDATE, 123456789L)
        prefs.putFloat(PreferenceMigrator.LEGACY_LAST_HORIZONTAL_ACCURACY, 5f)
        prefs.putFloat(PreferenceMigrator.LEGACY_LAST_VERTICAL_ACCURACY, 8f)

        migrate(30)

        val cached = JsonConvert.fromJson<GPSCacheData>(prefs.getString(CacheGPSModule.LAST_GPS)!!)
        assertNull(cached?.kalmanState)
        assertEquals(42.0, cached?.latitude)
        assertEquals(-72.0, cached?.longitude)
        assertEquals(123f, cached?.altitude)
        assertEquals(90f, cached?.bearing)
        assertEquals(3f, cached?.speed)
        assertEquals(123456789L, cached?.updateTimeMillis)
        assertEquals(5f, cached?.horizontalAccuracy)
        assertEquals(8f, cached?.verticalAccuracy)

        listOf(
            PreferenceMigrator.LEGACY_LAST_KALMAN_VARIANCE,
            PreferenceMigrator.LEGACY_LAST_KALMAN_VELOCITY_VARIANCE,
            PreferenceMigrator.LEGACY_LAST_LATITUDE,
            PreferenceMigrator.LEGACY_LAST_LONGITUDE,
            PreferenceMigrator.LEGACY_LAST_ALTITUDE,
            PreferenceMigrator.LEGACY_LAST_BEARING,
            PreferenceMigrator.LEGACY_LAST_SPEED,
            PreferenceMigrator.LEGACY_LAST_UPDATE,
            PreferenceMigrator.LEGACY_LAST_HORIZONTAL_ACCURACY,
            PreferenceMigrator.LEGACY_LAST_VERTICAL_ACCURACY
        ).forEach { assertFalse(prefs.contains(it)) }
    }

    @Test
    fun `migration 36 to 37 converts automatic location to GPS source`() {
        prefs.putBoolean(PreferenceMigrator.LEGACY_AUTO_LOCATION, true)

        migrate(36)

        assertEquals(
            GPSLocationSource.GPS.id,
            prefs.getString(context.getString(R.string.pref_location_source))
        )
        assertFalse(prefs.contains(PreferenceMigrator.LEGACY_AUTO_LOCATION))
    }

    @Test
    fun `migration 36 to 37 converts disabled automatic location to manual source`() {
        prefs.putBoolean(PreferenceMigrator.LEGACY_AUTO_LOCATION, false)

        migrate(36)

        assertEquals(
            GPSLocationSource.Manual.id,
            prefs.getString(context.getString(R.string.pref_location_source))
        )
        assertFalse(prefs.contains(PreferenceMigrator.LEGACY_AUTO_LOCATION))
    }

    @Test
    fun `migration 36 to 37 leaves source unset without legacy setting`() {
        migrate(36)

        assertFalse(prefs.contains(context.getString(R.string.pref_location_source)))
    }

    @Test
    fun `migration 37 to 38 places navigation above paths for new users`() {
        val repo = createMapLayerRepo()
        val enabledKey = MapLayerPreferenceRepo.getPreferenceKey(
            NavigationToolRegistration.MAP_ID,
            NavigationGeoJsonSource.SOURCE_ID,
            DefaultMapLayerDefinitions.ENABLED
        )
        prefs.putBoolean(enabledKey, false)
        // Navigation is below paths on the map views from an older migration
        repo.setActiveLayerIds(
            MapToolRegistration.MAP_ID,
            listOf(
                NavigationGeoJsonSource.SOURCE_ID,
                PathGeoJsonSource.SOURCE_ID,
                BeaconGeoJsonSource.SOURCE_ID
            )
        )
        val layers = listOf(PathGeoJsonSource.SOURCE_ID, BeaconGeoJsonSource.SOURCE_ID)
        repo.setActiveLayerIds(NavigationToolRegistration.MAP_ID, layers)
        repo.setActiveLayerIds(OfflineMapsToolRegistration.PHOTO_MAPS_ID, layers)

        migrate(37)

        for (mapId in mapIds) {
            assertEquals(
                listOf(
                    PathGeoJsonSource.SOURCE_ID,
                    NavigationGeoJsonSource.SOURCE_ID,
                    BeaconGeoJsonSource.SOURCE_ID
                ),
                repo.getActiveLayerIds(mapId)
            )
        }
        assertFalse(prefs.contains(enabledKey))
    }

    @Test
    fun `migration 37 to 38 adds navigation for returning users`() {
        AppState.isReturningUser = true

        val repo = createMapLayerRepo()

        migrate(37)

        for (mapId in mapIds) {
            assertEquals(listOf(NavigationGeoJsonSource.SOURCE_ID), repo.getActiveLayerIds(mapId))
        }
    }

    @Test
    fun `migration 37 to 38 keeps existing order for returning users`() {
        AppState.isReturningUser = true
        val repo = createMapLayerRepo()
        val layers = listOf(
            PathGeoJsonSource.SOURCE_ID,
            NavigationGeoJsonSource.SOURCE_ID,
            TrailMapsTileSource.SOURCE_ID
        )
        mapIds.forEach { repo.setActiveLayerIds(it, layers) }

        migrate(37)

        for (mapId in mapIds) {
            assertEquals(layers, repo.getActiveLayerIds(mapId))
        }
    }

    @Test
    fun `migrates GPS smoothing switch to percentage`() {
        val migration = PreferenceMigrator.migrations.first { it.fromVersion == 32 }
        for (enabled in listOf(null, false, true)) {
            val settings = InMemoryPreferences()
            enabled?.let { settings.putBoolean("pref_use_filtered_gps", it) }
            migration.action(mock(), settings)
            assertEquals(if (enabled == true) 50 else 0, settings.getInt("pref_gps_smoothing"))
            assertFalse(settings.contains("pref_use_filtered_gps"))
        }
    }

    @Test
    fun `migration preserves existing GPS smoothing percentage`() {
        prefs.putInt("pref_gps_smoothing", 45)
        prefs.putBoolean("pref_use_filtered_gps", false)
        PreferenceMigrator.migrations.first { it.fromVersion == 32 }.action(mock(), prefs)
        assertEquals(45, prefs.getInt("pref_gps_smoothing"))
        assertFalse(prefs.contains("pref_use_filtered_gps"))
    }

    @Test
    fun `migrates backtrack frequency for existing users`() {
        val settings = InMemoryPreferences()
        val context = backtrackContext()
        settings.putBoolean("backtrack_enabled", false)

        PreferenceMigrator.migrations.first { it.fromVersion == 34 }.action(context, settings)

        assertEquals(Duration.ofMinutes(15), settings.getDuration("backtrack_frequency"))
    }

    @Test
    fun `does not migrate backtrack frequency for new users`() {
        val settings = InMemoryPreferences()

        PreferenceMigrator.migrations.first { it.fromVersion == 34 }.action(backtrackContext(), settings)

        assertFalse(settings.contains("backtrack_frequency"))
    }

    @Test
    fun `migration preserves existing backtrack frequency`() {
        val settings = InMemoryPreferences()
        settings.putBoolean("backtrack_enabled", true)
        settings.putDuration("backtrack_frequency", Duration.ofMinutes(5))

        PreferenceMigrator.migrations.first { it.fromVersion == 34 }.action(backtrackContext(), settings)

        assertEquals(Duration.ofMinutes(5), settings.getDuration("backtrack_frequency"))
    }

    @Test
    fun `migrates weather frequency for existing users`() {
        val settings = InMemoryPreferences()
        settings.putBoolean("monitor_weather", false)

        PreferenceMigrator.migrations.first { it.fromVersion == 35 }.action(weatherContext(), settings)

        assertEquals(Duration.ofMinutes(15), settings.getDuration("weather_frequency"))
    }

    @Test
    fun `does not migrate weather frequency for new users`() {
        val settings = InMemoryPreferences()

        PreferenceMigrator.migrations.first { it.fromVersion == 35 }.action(weatherContext(), settings)

        assertFalse(settings.contains("weather_frequency"))
    }

    @Test
    fun `migration preserves existing weather frequency`() {
        val settings = InMemoryPreferences()
        settings.putBoolean("monitor_weather", true)
        settings.putDuration("weather_frequency", Duration.ofMinutes(5))

        PreferenceMigrator.migrations.first { it.fromVersion == 35 }.action(weatherContext(), settings)

        assertEquals(Duration.ofMinutes(5), settings.getDuration("weather_frequency"))
    }

    @Test
    fun `migrates lock screen switches to one mode`() {
        val cases = listOf(
            Triple(null, null, null),
            Triple(false, false, null),
            Triple(true, false, "navigating"),
            Triple(false, true, "open"),
            Triple(true, true, "open")
        )
        for ((navigating, open, expected) in cases) {
            val settings = InMemoryPreferences()
            navigating?.let { settings.putBoolean("pref_navigation_show_on_lock_screen", it) }
            open?.let { settings.putBoolean("pref_navigation_keep_unlocked", it) }

            PreferenceMigrator.migrations.first { it.fromVersion == 38 }
                .action(lockScreenContext(), settings)

            assertEquals(expected, settings.getString("pref_navigation_lock_screen_mode"))
            assertFalse(settings.contains("pref_navigation_show_on_lock_screen"))
            assertFalse(settings.contains("pref_navigation_keep_unlocked"))
        }
    }

    @Test
    fun `migrates four hour pressure history to six hours`() {
        val cases = listOf(null to null, "4" to "6", "12" to "12", "48" to "48")
        for ((stored, expected) in cases) {
            val settings = InMemoryPreferences()
            stored?.let { settings.putString("pressure_history", it) }

            PreferenceMigrator.migrations.first { it.fromVersion == 41 }.action(pressureHistoryContext(), settings)

            assertEquals(expected, settings.getString("pressure_history"))
        }
    }

    @Test
    fun `migrates the sleep sound to a selection of sounds`() {
        val cases = listOf(
            null to null,
            2L to "2",
            7L to "7",
            // Crickets, which also played a background of insects
            4L to "4,11,12",
            // Crickets without chirping, which was only the insects
            5L to "11,12",
            99L to null
        )
        for ((stored, expected) in cases) {
            val settings = InMemoryPreferences()
            stored?.let { settings.putLong("cache_sleep_sound_id", it) }

            PreferenceMigrator.migrations.first { it.fromVersion == 43 }.action(mock(), settings)

            assertEquals(expected, settings.getString("cache_sleep_sound_ids"), "Sound $stored")
            assertFalse(settings.contains("cache_sleep_sound_id"))
        }
    }

    @Test
    fun `keeps the closest tide off for returning users`() {
        val cases = listOf(
            Triple(true, null, false),
            Triple(true, true, true),
            Triple(true, false, false),
            Triple(false, null, null)
        )
        for ((isReturningUser, stored, expected) in cases) {
            val settings = InMemoryPreferences()
            stored?.let { settings.putBoolean("pref_show_nearest_tide", it) }
            AppState.isReturningUser = isReturningUser

            PreferenceMigrator.migrations.first { it.fromVersion == 45 }.action(showNearestTideContext(), settings)

            assertEquals(expected, settings.getBoolean("pref_show_nearest_tide"))
        }
    }

    @Test
    fun `keeps daily weather notifications on for returning users`() {
        val cases = listOf(
            Triple(true, null, true),
            Triple(true, true, true),
            Triple(true, false, false),
            Triple(false, null, null)
        )
        for ((isReturningUser, stored, expected) in cases) {
            val settings = InMemoryPreferences()
            stored?.let { settings.putBoolean("pref_daily_weather_notification", it) }
            AppState.isReturningUser = isReturningUser

            PreferenceMigrator.migrations.first { it.fromVersion == 46 }.action(weatherContext(), settings)

            assertEquals(expected, settings.getBoolean("pref_daily_weather_notification"))
        }
    }

    @Test
    fun `runs every migration in order for a new install`() {
        val ran = migrate()

        assertEquals(PreferenceMigrator.migrations, ran)
        assertVersion(PreferenceMigrator.version)
    }

    @Test
    fun `skips versions without a migration`() {
        val ran = migrate()

        // There is no 1 -> 2 migration, so version 2 is reached without running anything
        assertTrue(PreferenceMigrator.migrations.none { it.fromVersion == 1 })
        assertTrue(ran.none { it.fromVersion == 1 })
    }

    @Test
    fun `only runs migrations above the stored version`() {
        prefs.putInt(PreferenceMigrator.VERSION_KEY, PreferenceMigrator.version - 1)

        val ran = migrate()

        assertEquals(
            PreferenceMigrator.migrations.filter { it.fromVersion == PreferenceMigrator.version - 1 },
            ran
        )
        assertVersion(PreferenceMigrator.version)
    }

    @Test
    fun `does nothing when already up to date`() {
        prefs.putInt(PreferenceMigrator.VERSION_KEY, PreferenceMigrator.version)

        assertEquals(emptyList<PreferenceMigration>(), migrate())
        assertVersion(PreferenceMigrator.version)
    }

    @Test
    fun `does not downgrade a version from the future`() {
        val future = PreferenceMigrator.version + 5
        prefs.putInt(PreferenceMigrator.VERSION_KEY, future)

        assertEquals(emptyList<PreferenceMigration>(), migrate())
        assertVersion(future)
    }

    @Test
    fun `running the same migration twice leaves preferences unchanged`() {
        migrate()

        assertEquals(emptyList<PreferenceMigration>(), migrate())
        assertVersion(PreferenceMigrator.version)
    }

    @Test
    fun `retries a failed migration on the next run`() {
        val failAt = PreferenceMigrator.migrations.first().toVersion
        var shouldFail = true

        assertThrows(IllegalStateException::class.java) {
            migrator.migrate(prefs) { migration ->
                if (shouldFail && migration.toVersion == failAt) {
                    throw IllegalStateException("Migration failed")
                }
            }
        }

        // The version is left below the failed migration so it runs again
        assertVersion(failAt - 1)

        shouldFail = false
        val ran = migrate()

        assertTrue(ran.any { it.toVersion == failAt })
        assertVersion(PreferenceMigrator.version)
    }

    @Test
    fun `marks existing installs as returning users`() {
        prefs.putInt(PreferenceMigrator.VERSION_KEY, 1)

        migrate()

        assertTrue(AppState.isReturningUser)
    }

    @Test
    fun `does not mark new installs as returning users`() {
        migrate()

        assertFalse(AppState.isReturningUser)
    }

    @Test
    fun `every migration advances by single version`() {
        PreferenceMigrator.migrations.forEach {
            assertEquals(
                it.fromVersion + 1,
                it.toVersion,
                "Migration ${it.fromVersion} -> ${it.toVersion} skips a version"
            )
        }
    }

    @Test
    fun `every migration is within the current version`() {
        PreferenceMigrator.migrations.forEach {
            assertTrue(
                it.fromVersion >= 0 && it.toVersion <= PreferenceMigrator.version,
                "Migration ${it.fromVersion} -> ${it.toVersion} is outside of 0..${PreferenceMigrator.version}"
            )
        }
    }

    @Test
    fun `only one migration exists per version`() {
        val duplicates = PreferenceMigrator.migrations
            .groupBy { it.fromVersion }
            .filterValues { it.size > 1 }
            .keys

        assertEquals(emptySet<Int>(), duplicates, "Duplicate migrations from version $duplicates")
    }

    private fun migrate(): List<PreferenceMigration> {
        val ran = mutableListOf<PreferenceMigration>()
        migrator.migrate(prefs) { ran.add(it) }
        return ran
    }

    private fun migrate(fromVersion: Int) {
        PreferenceMigrator.migrations.first { it.fromVersion == fromVersion }.action(context, prefs)
    }

    private fun createMapLayerRepo(): MapLayerPreferenceRepo {
        val preferences = prefs
        DependencyRegistry.addSingleton(
            mock<PreferencesSubsystem> { on { this.preferences } doReturn preferences }
        )
        return MapLayerPreferenceRepo().also { DependencyRegistry.addSingleton(it) }
    }

    private fun assertVersion(expected: Int) {
        // An unset version means the install has not been migrated yet
        assertEquals(expected, prefs.getInt(PreferenceMigrator.VERSION_KEY) ?: 0)
    }

    private fun backtrackContext(): Context {
        return mock<Context>().also {
            whenever(it.getString(R.string.pref_backtrack_enabled)).thenReturn("backtrack_enabled")
            whenever(it.getString(R.string.pref_backtrack_frequency)).thenReturn("backtrack_frequency")
        }
    }

    private fun lockScreenContext(): Context {
        return mock<Context>().also {
            whenever(it.getString(R.string.pref_navigation_lock_screen_mode))
                .thenReturn("pref_navigation_lock_screen_mode")
        }
    }

    private fun pressureHistoryContext(): Context {
        return mock<Context>().also {
            whenever(it.getString(R.string.pref_pressure_history)).thenReturn("pressure_history")
        }
    }

    private fun showNearestTideContext(): Context {
        return mock<Context>().also {
            whenever(it.getString(R.string.pref_show_nearest_tide)).thenReturn("pref_show_nearest_tide")
        }
    }

    private fun weatherContext(): Context {
        return mock<Context>().also {
            whenever(it.getString(R.string.pref_daily_weather_notification)).thenReturn("pref_daily_weather_notification")
            whenever(it.getString(R.string.pref_monitor_weather)).thenReturn("monitor_weather")
            whenever(it.getString(R.string.pref_weather_update_frequency)).thenReturn("weather_frequency")
        }
    }
}

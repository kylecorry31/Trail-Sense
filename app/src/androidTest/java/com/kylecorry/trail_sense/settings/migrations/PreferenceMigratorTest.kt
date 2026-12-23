package com.kylecorry.trail_sense.settings.migrations

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kylecorry.andromeda.preferences.IPreferences
import com.kylecorry.andromeda.preferences.Preference
import com.kylecorry.andromeda.preferences.putIntArray
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.AppState
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.shared.preferences.SessionStateSubsystem
import com.kylecorry.trail_sense.test_utils.TestUtils
import com.kylecorry.trail_sense.tools.navigation.infrastructure.Navigator
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration

@RunWith(AndroidJUnit4::class)
class PreferenceMigratorTest {

    private val context = TestUtils.context
    private lateinit var prefs: IPreferences
    private var snapshot: Collection<Preference> = emptyList()

    @Before
    fun setUp() {
        prefs = PreferencesSubsystem.getInstance(context).preferences
        snapshot = prefs.getAll().toList()
        prefs.clear()
        AppState.isReturningUser = false
    }

    @After
    fun tearDown() {
        prefs.clear()
        prefs.putAll(snapshot, clearOthers = true)
        AppState.isReturningUser = false
    }

    @Test
    fun migration6To7ConvertsTheOdometerDistanceToSteps() {
        UserPreferences(context).pedometer.stepLength =
            com.kylecorry.sol.units.Distance.meters(0.5f)
        prefs.putFloat("odometer_distance", 100f)
        prefs.putString("last_odometer_location", "0,0")

        migrate(6)

        assertEquals(200L, prefs.getLong("cache_steps"))
        assertFalse(prefs.contains("odometer_distance"))
        assertFalse(prefs.contains("last_odometer_location"))
    }

    // Not testing the happy path because it depends on screen dpi
    @Test
    fun migration7To8LeavesAnUncalibratedRulerAlone() {
        val ruler = UserPreferences(context).ruler
        ruler.rulerScale = 1f

        migrate(7)

        assertEquals(1f, ruler.rulerScale, 0.0001f)
    }

    @Test
    fun migration8To9ConvertsTheUpdateFrequenciesToDurations() {
        prefs.putString("pref_backtrack_frequency", "30")
        prefs.putString("pref_weather_update_frequency", "45")

        migrate(8)

        val userPrefs = UserPreferences(context)
        assertEquals(Duration.ofMinutes(30), userPrefs.paths.backtrackRecordFrequency)
        assertEquals(Duration.ofMinutes(45), userPrefs.weather.weatherUpdateFrequency)
    }

    @Test
    fun migration9To10SetsPressureSmoothingWhenTheV2CalibrationWasOff() {
        val keys = listOf(
            "pref_barometer_altitude_outlier",
            "pref_barometer_altitude_smoothing",
            "pref_experimental_sea_level_calibration_v2"
        )
        prefs.putString("pref_barometer_altitude_outlier", "1")
        prefs.putString("pref_barometer_altitude_smoothing", "1")
        prefs.putBoolean("pref_experimental_sea_level_calibration_v2", false)

        migrate(9)

        assertEquals(15f, UserPreferences(context).weather.pressureSmoothing, 0.0001f)
        keys.forEach { assertFalse(it, prefs.contains(it)) }
    }

    @Test
    fun migration12To13ResetsTheThermometerCalibration() {
        val thermometer = UserPreferences(context).thermometer
        thermometer.minActualTemperature = 5f
        thermometer.maxActualTemperature = 50f

        migrate(12)

        assertEquals(0f, thermometer.minActualTemperature, 0.0001f)
        assertEquals(100f, thermometer.maxActualTemperature, 0.0001f)
    }

    @Test
    fun migration13To14RemovesTheLegacyCompassPreference() {
        prefs.putBoolean("pref_use_legacy_compass_2", true)

        migrate(13)

        assertFalse(prefs.contains("pref_use_legacy_compass_2"))
        // The source is whatever this device supports, so only the fact that one was chosen is checked
        assertTrue(prefs.contains(context.getString(R.string.pref_compass_source)))
    }

    @Test
    fun migration14To15WritesTheImplicitUnitDefaultsToDisk() {
        val unitKeys = listOf(
            R.string.pref_use_24_hour,
            R.string.pref_distance_units,
            R.string.pref_weight_units,
            R.string.pref_pressure_units,
            R.string.pref_temperature_units
        ).map { context.getString(it) }
        // An explicit choice must survive the defaults being written
        prefs.putString(context.getString(R.string.pref_distance_units), "meters")
        unitKeys.filter { it != context.getString(R.string.pref_distance_units) }
            .forEach { assertFalse(it, prefs.contains(it)) }

        migrate(14)

        unitKeys.forEach { assertTrue(it, prefs.contains(it)) }
        assertEquals("meters", prefs.getString(context.getString(R.string.pref_distance_units)))
    }

    @Test
    fun migration15To16EnablesCliffHeightWhenItWasUsed() {
        prefs.putBoolean("cache_dialog_tool_cliff_height", true)

        migrate(15)

        assertTrue(UserPreferences(context).isCliffHeightEnabled)
    }

    @Test
    fun migration15To16LeavesCliffHeightDisabledWhenItWasNeverUsed() {
        UserPreferences(context).isCliffHeightEnabled = false

        migrate(15)

        assertFalse(UserPreferences(context).isCliffHeightEnabled)
    }

    @Test
    fun migration19To20RemovesTheLastDestinationBearing() {
        prefs.putFloat("last_dest_bearing", 90f)

        migrate(19)

        // The navigator is updated asynchronously, so only the removal is checked here
        assertFalse(prefs.contains("last_dest_bearing"))
    }

    @Test
    fun migration25To26ConvertsTheViewDistanceToARadarScale() {
        prefs.putString("pref_navigation_view_distance", "2")

        migrate(25)

        val scale = prefs.getFloat("cache_radar_compass_state_scale")!!
        assertTrue("Expected a positive scale but was $scale", scale > 0f)
        assertFalse(prefs.contains("pref_navigation_view_distance"))
    }

    // Migration 28 -> 29 is tested separately since it kicks off a background service

    @Test
    fun migration39To40MovesBeaconNavigationToSessionState() {
        val sessionState = SessionStateSubsystem.getInstance(context).preferences
        prefs.putLong(Navigator.BEACON_DESTINATION_ID_KEY, 42L)

        try {
            migrate(39)

            assertEquals(42L, sessionState.getLong(Navigator.BEACON_DESTINATION_ID_KEY))
            assertFalse(prefs.contains(Navigator.BEACON_DESTINATION_ID_KEY))
        } finally {
            sessionState.remove(Navigator.BEACON_DESTINATION_ID_KEY)
        }
    }

    @Test
    fun migration40To41ResetsPressureSmoothingUnlessItWasOff() {
        val key = context.getString(R.string.pref_barometer_pressure_smoothing)

        for (value in listOf(150, 300, 1000)) {
            prefs.putInt(key, value)
            migrate(40)
            assertFalse(prefs.contains(key))
            assertEquals(50f, UserPreferences(context).weather.pressureSmoothing, 0.0001f)
        }

        prefs.putInt(key, 0)
        migrate(40)
        assertEquals(0, prefs.getInt(key))

        prefs.remove(key)
        migrate(40)
        assertFalse(prefs.contains(key))
    }

    @Test
    fun migration44To45PreservesTheDisplayedQuickActionOrder() {
        val key = context.getString(R.string.pref_tool_quick_actions)
        migrate(44)
        assertFalse(prefs.contains(key))

        prefs.putIntArray(key, listOf(Tools.QUICK_ACTION_WHISTLE, Tools.QUICK_ACTION_RULER))
        migrate(44)
        assertEquals(
            listOf(Tools.QUICK_ACTION_RULER, Tools.QUICK_ACTION_WHISTLE),
            UserPreferences(context).toolQuickActions
        )
    }

    private fun migrate(fromVersion: Int) {
        val migration = PreferenceMigrator.migrations.first { it.fromVersion == fromVersion }
        migration.action(context, prefs)
    }

    companion object {
        @JvmStatic
        @BeforeClass
        fun setUpClass() {
            TestUtils.setupApplication()
        }
    }
}

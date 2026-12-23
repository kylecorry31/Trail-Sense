package com.kylecorry.trail_sense.shared.preferences

import com.kylecorry.trail_sense.settings.migrations.InMemoryPreferences
import com.kylecorry.trail_sense.shared.alerts.AlertMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource

internal class AlertModePreferenceTest {

    private val prefs = InMemoryPreferences()

    @ParameterizedTest
    @CsvSource(
        ", , true, Notification",
        ", , false, Off",
        "true, , false, Notification",
        "false, , true, Off",
        "true, true, false, Alarm",
        "true, false, false, Notification",
        "false, true, true, Off",
    )
    fun `reads the existing on off and alarm settings`(
        isEnabled: Boolean?,
        useAlarm: Boolean?,
        enabledByDefault: Boolean,
        expected: AlertMode
    ) {
        isEnabled?.let { prefs.putBoolean(ENABLED, it) }
        useAlarm?.let { prefs.putBoolean(ALARM, it) }

        val mode by AlertModePreference(prefs, ENABLED, ALARM, enabledByDefault)

        assertEquals(expected, mode)
    }

    @ParameterizedTest
    @EnumSource(AlertMode::class)
    fun `keeps the selected mode`(selected: AlertMode) {
        var mode by AlertModePreference(prefs, ENABLED, ALARM)

        mode = selected

        assertEquals(selected, mode)
    }

    @Test
    fun `remembers the alarm when the alert is turned off and back on elsewhere`() {
        var mode by AlertModePreference(prefs, ENABLED, ALARM)

        mode = AlertMode.Alarm
        mode = AlertMode.Off
        prefs.putBoolean(ENABLED, true)

        assertEquals(AlertMode.Alarm, mode)
    }

    @Test
    fun `an alert without an on off setting is always on`() {
        var mode by AlertModePreference(prefs, null, ALARM, enabledByDefault = false)

        assertEquals(AlertMode.Notification, mode)
        mode = AlertMode.Alarm
        assertEquals(AlertMode.Alarm, mode)
    }

    private companion object {
        const val ENABLED = "enabled"
        const val ALARM = "alarm"
    }
}

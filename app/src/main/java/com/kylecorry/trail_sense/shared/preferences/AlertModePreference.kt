package com.kylecorry.trail_sense.shared.preferences

import com.kylecorry.andromeda.preferences.IPreferences
import com.kylecorry.trail_sense.shared.alerts.AlertMode
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/**
 * The alarm choice is stored separately, so it is kept while the alert is off.
 *
 * @param enabledKey the key of the on/off preference, or null if the alert can't be turned off
 */
class AlertModePreference(
    private val prefs: IPreferences,
    private val enabledKey: String?,
    private val alarmKey: String,
    private val enabledByDefault: Boolean = true
) : ReadWriteProperty<Any?, AlertMode> {

    override fun getValue(thisRef: Any?, property: KProperty<*>): AlertMode {
        val isEnabled = enabledKey == null || prefs.getBoolean(enabledKey) ?: enabledByDefault
        return when {
            !isEnabled -> AlertMode.Off
            prefs.getBoolean(alarmKey) == true -> AlertMode.Alarm
            else -> AlertMode.Notification
        }
    }

    override fun setValue(thisRef: Any?, property: KProperty<*>, value: AlertMode) {
        enabledKey?.let { prefs.putBoolean(it, value != AlertMode.Off) }
        if (value != AlertMode.Off) {
            prefs.putBoolean(alarmKey, value == AlertMode.Alarm)
        }
    }
}

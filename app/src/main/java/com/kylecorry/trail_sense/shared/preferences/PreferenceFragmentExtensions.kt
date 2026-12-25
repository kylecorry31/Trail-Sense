package com.kylecorry.trail_sense.shared.preferences

import android.widget.NumberPicker
import androidx.preference.ListPreference
import androidx.preference.Preference
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.core.system.Intents
import com.kylecorry.andromeda.fragments.AndromedaPreferenceFragment
import com.kylecorry.andromeda.fragments.observe
import com.kylecorry.andromeda.notify.Notify
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.DistanceUnits
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.CustomUiUtils
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.Units
import com.kylecorry.trail_sense.shared.alerts.AlertMode
import kotlin.reflect.KMutableProperty0

/**
 * @param setup runs once, for anything that doesn't depend on the current settings
 * @param render sets what the preference shows from the current settings. It runs again when any setting changes.
 */
fun <T : Preference> AndromedaPreferenceFragment.setupSetting(
    preference: T?,
    setup: T.() -> Unit = {},
    render: T.() -> Unit,
    onClick: ((preference: T) -> Unit)? = null
) {
    preference ?: return
    preference.setup()
    preference.render()
    observe(PreferencesSubsystem.getInstance(requireContext()).preferences.onChange) { preference.render() }
    onClick?.let {
        preference.setOnPreferenceClickListener {
            onClick(preference)
            true
        }
    }
}

/**
 * @param options the values the user can choose and their names, in the order to show them
 * @param getId the text to save for a value
 */
fun <T> ListPreference.setOptions(options: Map<T, String>, getId: (T) -> String = { it.toString() }) {
    entries = options.values.toTypedArray()
    entryValues = options.keys.map(getId).toTypedArray()
}

fun AndromedaPreferenceFragment.setupNotificationSetting(
    key: String,
    channelId: String,
    channelName: String
) {
    val pref = preferenceManager.findPreference<Preference>(key)
    val summaryProvider = {
        val isBlocked = Notify.isChannelBlocked(requireContext(), channelId)
        if (isBlocked) getString(R.string.off) else getString(R.string.on)
    }

    pref?.title = getString(R.string.notifications_channel, channelName)

    pref?.summary = summaryProvider.invoke()

    pref?.setOnPreferenceClickListener {
        val intent = Intents.notificationSettings(requireContext(), channelId)
        getResult(intent) { _, _ ->
            pref.summary = summaryProvider.invoke()
        }
        true
    }
}

fun AndromedaPreferenceFragment.setupDistanceSetting(
    holderKey: String,
    getDistance: () -> Distance?,
    setDistance: (Distance?) -> Unit,
    units: List<DistanceUnits>,
    showFeetAndInches: Boolean = false,
    allowNegative: Boolean = false,
    decimalPlacesOverride: Int? = null,
    description: String? = null
) {
    val pref = preferenceManager.findPreference<Preference>(holderKey)
    val formatter = FormatService.getInstance(requireContext())
    val sortedUnits = formatter.sortDistanceUnits(units)
    pref?.setOnPreferenceClickListener {
        CustomUiUtils.pickDistance(
            requireContext(),
            sortedUnits,
            getDistance(),
            pref.title.toString(),
            showFeetAndInches = showFeetAndInches,
            allowNegative = allowNegative,
            description = description
        ) { distance, cancelled ->
            if (cancelled) {
                return@pickDistance
            }
            setDistance(distance)

            // WHY: Reload the saved value because it will be in relative units
            val current = getDistance()
            pref.summary = current?.let {
                formatter.formatDistance(
                    current,
                    decimalPlacesOverride ?: Units.getDecimalPlaces(current.units)
                )
            } ?: getString(R.string.dash)
        }
        true
    }
    val current = getDistance()
    pref?.summary = current?.let {
        formatter.formatDistance(
            current,
            decimalPlacesOverride ?: Units.getDecimalPlaces(current.units)
        )
    } ?: getString(R.string.dash)
}

fun AndromedaPreferenceFragment.setupNumberPickerSetting(
    holderKey: String,
    getValue: () -> Int,
    setValue: (Int) -> Unit,
    minValue: Int = 1,
    maxValue: Int = 10,
    formatValue: (Int) -> String = { it.toString() }
) {
    val pref = preferenceManager.findPreference<Preference>(holderKey)

    pref?.setOnPreferenceClickListener {
        val picker = NumberPicker(requireContext())
        picker.minValue = minValue
        picker.maxValue = maxValue
        picker.value = getValue()
        picker.wrapSelectorWheel = false

        Alerts.dialog(
            requireContext(),
            pref.title.toString(),
            contentView = picker
        ) { cancelled ->
            if (!cancelled) {
                setValue(picker.value)
                pref.summary = formatValue(picker.value)
            }
        }
        true
    }

    pref?.summary = formatValue(getValue())
}

fun AndromedaPreferenceFragment.setupAlertModeSetting(
    preference: ListPreference?,
    mode: KMutableProperty0<AlertMode>,
    canTurnOff: Boolean = true,
    onModeChanged: (AlertMode) -> Unit = {}
) {
    val names = mapOf(
        AlertMode.Off to getString(R.string.off),
        AlertMode.Notification to getString(R.string.alert_mode_notification),
        AlertMode.Alarm to getString(R.string.alert_mode_alarm)
    ).filterKeys { canTurnOff || it != AlertMode.Off }
    preference?.setOptions(names) { it.name }
    preference?.summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
    preference?.value = mode.get().name
    preference?.setOnPreferenceChangeListener { _, newValue ->
        val newMode = AlertMode.valueOf(newValue as String)
        mode.set(newMode)
        onModeChanged(newMode)
        true
    }
}

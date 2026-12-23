package com.kylecorry.trail_sense.tools.astronomy.ui

import android.os.Bundle
import android.view.View
import androidx.preference.ListPreference
import com.kylecorry.andromeda.fragments.asLiveData
import com.kylecorry.andromeda.fragments.AndromedaPreferenceFragment
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.luna.concurrency.onMain
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.alerts.AlertMode
import com.kylecorry.trail_sense.shared.permissions.requestNotifications
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.shared.preferences.setupAlertModeSetting
import com.kylecorry.trail_sense.tools.astronomy.AstronomyToolRegistration
import com.kylecorry.trail_sense.tools.astronomy.infrastructure.receivers.SunriseAlarmReceiver
import com.kylecorry.trail_sense.tools.astronomy.infrastructure.receivers.SunsetAlarmReceiver
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import java.time.Duration

class AstronomySettingsFragment : AndromedaPreferenceFragment() {

    private lateinit var prefs: UserPreferences
    private var prefleftButton: ListPreference? = null
    private var prefrightButton: ListPreference? = null
    private var prefSunsetAlerts: ListPreference? = null
    private var prefSunriseAlerts: ListPreference? = null
    private val sunsetService by lazy {
        Tools.getService(
            requireContext(),
            AstronomyToolRegistration.SERVICE_SUNSET_ALERTS
        )!!
    }
    private val sunriseService by lazy {
        Tools.getService(
            requireContext(),
            AstronomyToolRegistration.SERVICE_SUNRISE_ALERTS
        )!!
    }
    private val formatter by lazy { FormatService.getInstance(requireContext()) }

    override fun onResume() {
        super.onResume()
        Tools.subscribe(
            AstronomyToolRegistration.BROADCAST_SUNSET_ALERTS_ENABLED,
            ::onSunsetAlertsChanged
        )
        Tools.subscribe(
            AstronomyToolRegistration.BROADCAST_SUNSET_ALERTS_DISABLED,
            ::onSunsetAlertsChanged
        )
        Tools.subscribe(
            AstronomyToolRegistration.BROADCAST_SUNRISE_ALERTS_ENABLED,
            ::onSunriseAlertsChanged
        )
        Tools.subscribe(
            AstronomyToolRegistration.BROADCAST_SUNRISE_ALERTS_DISABLED,
            ::onSunriseAlertsChanged
        )
    }

    override fun onPause() {
        super.onPause()
        Tools.unsubscribe(
            AstronomyToolRegistration.BROADCAST_SUNSET_ALERTS_ENABLED,
            ::onSunsetAlertsChanged
        )
        Tools.unsubscribe(
            AstronomyToolRegistration.BROADCAST_SUNSET_ALERTS_DISABLED,
            ::onSunsetAlertsChanged
        )
        Tools.unsubscribe(
            AstronomyToolRegistration.BROADCAST_SUNRISE_ALERTS_ENABLED,
            ::onSunriseAlertsChanged
        )
        Tools.unsubscribe(
            AstronomyToolRegistration.BROADCAST_SUNRISE_ALERTS_DISABLED,
            ::onSunriseAlertsChanged
        )
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.astronomy_preferences, rootKey)
        val userPrefs = UserPreferences(requireContext())
        prefs = userPrefs

        prefleftButton = list(R.string.pref_astronomy_quick_action_left)
        prefrightButton = list(R.string.pref_astronomy_quick_action_right)

        prefSunsetAlerts = list(R.string.pref_sunset_alert_mode_holder)
        prefSunriseAlerts = list(R.string.pref_sunrise_alert_mode_holder)

        val actions = Tools.getQuickActions(requireContext())
        val actionNames = actions.map { it.name }
        val actionValues = actions.map { it.id.toString() }

        prefleftButton?.entries = actionNames.toTypedArray()
        prefrightButton?.entries = actionNames.toTypedArray()

        prefleftButton?.entryValues = actionValues.toTypedArray()
        prefrightButton?.entryValues = actionValues.toTypedArray()

        switch(R.string.pref_start_camera_in_3d_view)?.isVisible =
            Tools.isToolAvailable(requireContext(), Tools.AUGMENTED_REALITY)

        setupAlertModeSetting(prefSunsetAlerts, prefs.astronomy::sunsetAlertMode) {
            updateSunsetAlertTime()
            inBackground {
                if (it != AlertMode.Off) {
                    SunsetAlarmReceiver.enable(this@AstronomySettingsFragment, true)
                } else {
                    sunsetService.disable()
                }
            }
        }

        setupAlertModeSetting(prefSunriseAlerts, prefs.astronomy::sunriseAlertMode) {
            updateSunriseAlertTime()
            inBackground {
                if (it != AlertMode.Off) {
                    SunriseAlarmReceiver.enable(this@AstronomySettingsFragment, true)
                } else {
                    sunriseService.disable()
                }
            }
        }

        listOf(
            R.string.pref_send_lunar_eclipse_alerts,
            R.string.pref_send_solar_eclipse_alerts,
            R.string.pref_send_meteor_shower_alerts
        ).forEach { key ->
            val alertSwitch = switch(key)
            onClick(alertSwitch) {
                if (alertSwitch?.isChecked == true) {
                    requestNotifications()
                }
            }
        }

        list(R.string.pref_sunrise_alert_time)?.apply {
            setTimeEntries(
                this, listOf(
                    0L,
                    15L,
                    30L,
                    45L,
                    60L,
                    90L,
                    120L
                )
            )
        }

        list(R.string.pref_sunset_alert_time)?.apply {
            setTimeEntries(
                this, listOf(
                    30L,
                    60L,
                    90L,
                    120L,
                    150L,
                    180L
                )
            )
        }

        updateSunsetAlertTime()
        updateSunriseAlertTime()
    }

    private fun updateSunsetAlertTime() {
        list(R.string.pref_sunset_alert_time)?.isEnabled = prefs.astronomy.sunsetAlertMode != AlertMode.Off
    }

    private fun updateSunriseAlertTime() {
        list(R.string.pref_sunrise_alert_time)?.isEnabled = prefs.astronomy.sunriseAlertMode != AlertMode.Off
    }

    private fun setTimeEntries(pref: ListPreference, minutes: List<Long>) {
        val entries = minutes.map { formatter.formatDuration(Duration.ofMinutes(it)) }
            .toTypedArray()
        val values = minutes.map { it.toString() }.toTypedArray()
        pref.entries = entries
        pref.entryValues = values
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val sunsetAlertTimeKey = getString(R.string.pref_sunset_alert_time)
        val sunriseAlertTimeKey = getString(R.string.pref_sunrise_alert_time)

        PreferencesSubsystem.getInstance(requireContext()).preferences.onChange.asLiveData()
            .observe(viewLifecycleOwner) {
                if (it == sunsetAlertTimeKey) {
                    inBackground {
                        sunsetService.restart()
                    }
                } else if (it == sunriseAlertTimeKey) {
                    inBackground {
                        sunriseService.restart()
                    }
                }
            }
    }

    private suspend fun onSunsetAlertsChanged(data: Bundle) = onMain {
        prefSunsetAlerts?.value = prefs.astronomy.sunsetAlertMode.name
        updateSunsetAlertTime()
    }

    private suspend fun onSunriseAlertsChanged(data: Bundle) = onMain {
        prefSunriseAlerts?.value = prefs.astronomy.sunriseAlertMode.name
        updateSunriseAlertTime()
    }
}

package com.kylecorry.trail_sense.tools.navigation.ui

import android.os.Bundle
import android.text.InputType
import androidx.annotation.StringRes
import androidx.preference.ListPreference
import com.kylecorry.andromeda.fragments.AndromedaPreferenceFragment
import com.kylecorry.andromeda.fragments.show
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.CustomUiUtils
import com.kylecorry.trail_sense.shared.DistanceUtils
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.alerts.AlertMode
import com.kylecorry.trail_sense.shared.preferences.setupAlertModeSetting
import com.kylecorry.trail_sense.tools.navigation.domain.Destination
import com.kylecorry.trail_sense.shared.DistanceUtils.toRelativeDistance
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.map_layers.preferences.ui.MapLayersBottomSheet
import com.kylecorry.trail_sense.shared.permissions.alertNoActivityRecognitionPermission
import com.kylecorry.trail_sense.shared.permissions.requestActivityRecognition
import com.kylecorry.trail_sense.shared.permissions.requestBackgroundNavigationPermission
import com.kylecorry.trail_sense.shared.permissions.requestNotifications
import com.kylecorry.trail_sense.shared.preferences.setupDistanceSetting
import com.kylecorry.trail_sense.shared.sensors.SensorService
import com.kylecorry.trail_sense.tools.navigation.NavigationToolRegistration
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools

class NavigationSettingsFragment : AndromedaPreferenceFragment() {

    private var prefLeftButton: ListPreference? = null
    private var prefRightButton: ListPreference? = null
    private val hasCompass by lazy { SensorService(requireContext()).hasCompass() }

    private lateinit var prefs: UserPreferences

    private var layerSheet: MapLayersBottomSheet? = null

    private fun bindPreferences() {
        prefLeftButton = list(R.string.pref_navigation_quick_action_left)
        prefRightButton = list(R.string.pref_navigation_quick_action_right)
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.navigation_preferences, rootKey)
        val userPrefs = UserPreferences(requireContext())
        prefs = userPrefs
        bindPreferences()

        val actions = Tools.getQuickActions(requireContext())
        val actionNames = actions.map { it.name }
        val actionValues = actions.map { it.id.toString() }

        prefLeftButton?.entries = actionNames.toTypedArray()
        prefRightButton?.entries = actionNames.toTypedArray()

        prefLeftButton?.entryValues = actionValues.toTypedArray()
        prefRightButton?.entryValues = actionValues.toTypedArray()

        setupDistanceSetting(
            getString(R.string.pref_nearby_radius_holder),
            { relative(Distance.meters(userPrefs.navigation.maxBeaconDistance), userPrefs) },
            { distance ->
                if (distance != null && distance.value > 0) {
                    userPrefs.navigation.maxBeaconDistance = distance.meters().value
                }
            },
            DistanceUtils.hikingDistanceUnits
        )

        val maxBearingDistanceFormatted = relative(
            Destination.Bearing.maxBearingDistance,
            userPrefs
        ).let { FormatService.getInstance(requireContext()).formatDistance(it) }

        setupDistanceSetting(
            getString(R.string.pref_bearing_distance_holder),
            { relative(userPrefs.navigation.bearingDistance, userPrefs) },
            { distance ->
                if (distance != null && distance.value > 0) {
                    userPrefs.navigation.bearingDistance = distance
                }
            },
            DistanceUtils.hikingDistanceUnits,
            description = getString(R.string.bearing_length_description) +
                    "\n" + getString(R.string.bearing_length_max, maxBearingDistanceFormatted)
        )

        setupBackgroundNavigation()
        setupAlerts()

        editText(R.string.pref_num_visible_beacons)
            ?.setOnBindEditTextListener { editText ->
                editText.inputType = InputType.TYPE_CLASS_NUMBER
            }

        onChange(list(R.string.pref_navigation_speedometer_type)) {
            if (it == "instant_pedometer") {
                onCurrentPaceSpeedometerSelected()
            }
        }

        if (!hasCompass) {
            switch(R.string.pref_display_multi_beacons)?.isChecked = true

            listOf(
                preference(R.string.pref_display_multi_beacons),
                preference(R.string.pref_num_visible_beacons),
                preference(R.string.pref_nearby_radius_holder),
                preference(R.string.pref_nearby_linear_only),
                preference(R.string.pref_show_linear_compass),
                preference(R.string.pref_navigation_show_azimuth_indicator)
            ).forEach {
                it?.isVisible = false
            }
        } else {
            preference(R.string.pref_show_dial_ticks_when_no_compass)?.isVisible = false
        }

        onClick(preference(R.string.pref_map_layer_button)) {
            layerSheet?.dismiss()
            layerSheet = MapLayersBottomSheet(
                NavigationToolRegistration.MAP_ID
            )
            layerSheet?.show(this)
        }
    }

    private fun setupBackgroundNavigation() {
        val enabled = switch(R.string.pref_background_navigation_enabled)
        enabled?.setOnPreferenceChangeListener { _, newValue ->
            if (newValue == true) {
                requestBackgroundNavigationPermission { granted ->
                    if (granted) {
                        enabled.isChecked = true
                        requestNotifications()
                    }
                }
            }
            newValue == false
        }

        val formatter = getAppService<FormatService>()
        val interval = preference(R.string.pref_background_navigation_interval_holder)
        interval?.summary =
            formatter.formatDuration(prefs.navigation.backgroundNavigationInterval, includeSeconds = true)
        onClick(interval) {
            CustomUiUtils.pickDuration(
                requireContext(),
                prefs.navigation.backgroundNavigationInterval,
                getString(R.string.pref_background_navigation_interval_title),
                getString(R.string.actual_frequency_disclaimer) + "\n\n" +
                        getString(R.string.backtrack_battery_warning),
                hint = getString(R.string.frequency),
                showSeconds = true
            ) {
                if (it != null && !it.isZero) {
                    prefs.navigation.backgroundNavigationInterval = it
                    interval?.summary = formatter.formatDuration(it, includeSeconds = true)
                }
            }
        }
    }

    private fun setupAlerts() {
        val navigation = prefs.navigation
        setupAlertModeSetting(
            list(R.string.pref_navigation_arrived_alert_holder),
            navigation::arrivedAlertMode,
            onModeChanged = ::onAlertModeChanged
        )
        setupAlertModeSetting(
            list(R.string.pref_navigation_off_track_alert_holder),
            navigation::offTrackAlertMode,
            onModeChanged = ::onAlertModeChanged
        )
        setupAlertDistance(
            R.string.pref_navigation_arrival_distance,
            R.string.navigation_arrival_distance_description,
            { navigation.arrivalDistance },
            { navigation.arrivalDistance = it }
        )
        setupAlertDistance(
            R.string.pref_navigation_off_track_distance,
            R.string.navigation_off_track_distance_description,
            { navigation.offTrackDistance },
            { navigation.offTrackDistance = it }
        )
    }

    private fun onAlertModeChanged(mode: AlertMode) {
        if (mode != AlertMode.Off) {
            requestNotifications()
        }
    }

    private fun setupAlertDistance(
        @StringRes key: Int,
        @StringRes description: Int,
        getDistance: () -> Distance,
        setDistance: (Distance) -> Unit
    ) {
        setupDistanceSetting(
            getString(key),
            { relative(getDistance(), prefs) },
            { distance ->
                if (distance != null && distance.value > 0) {
                    setDistance(distance)
                }
            },
            DistanceUtils.hikingDistanceUnits,
            description = getString(description)
        )
    }

    private fun relative(distance: Distance, prefs: UserPreferences): Distance {
        return distance.convertTo(prefs.baseDistanceUnits).toRelativeDistance()
    }

    override fun onPause() {
        super.onPause()
        layerSheet?.dismiss()
    }

    private fun onCurrentPaceSpeedometerSelected() {
        requestActivityRecognition { hasPermission ->
            if (!hasPermission) {
                alertNoActivityRecognitionPermission()
            }
        }
    }
}

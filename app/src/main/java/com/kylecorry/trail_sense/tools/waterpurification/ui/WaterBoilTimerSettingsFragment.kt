package com.kylecorry.trail_sense.tools.waterpurification.ui

import android.os.Bundle
import com.kylecorry.andromeda.fragments.AndromedaPreferenceFragment
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.preferences.setupAlertModeSetting

class WaterBoilTimerSettingsFragment : AndromedaPreferenceFragment() {
    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.water_boil_timer_preferences, rootKey)
        val prefs = getAppService<UserPreferences>().waterBoilTimer
        setupAlertModeSetting(list(R.string.pref_water_boil_timer_alert_mode_holder), prefs::alertMode, canTurnOff = false)
    }
}

package com.kylecorry.trail_sense.tools.turn_back.ui

import android.os.Bundle
import com.kylecorry.andromeda.fragments.AndromedaPreferenceFragment
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.preferences.setupAlertModeSetting

class TurnBackSettingsFragment : AndromedaPreferenceFragment() {
    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.turn_back_preferences, rootKey)
        val prefs = getAppService<UserPreferences>().turnBack
        setupAlertModeSetting(list(R.string.pref_turn_back_alert_mode_holder), prefs::alertMode, canTurnOff = false)
    }
}

package com.kylecorry.trail_sense.tools.turn_back.infrastructure

import android.content.Context
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.settings.infrastructure.PreferenceRepo
import com.kylecorry.trail_sense.shared.preferences.AlertModePreference

class TurnBackPreferences(context: Context) : PreferenceRepo(context) {
    var alertMode by AlertModePreference(
        cache,
        null,
        getString(R.string.pref_turn_back_use_alarm)
    )
}

package com.kylecorry.trail_sense.tools.waterpurification.infrastructure

import android.content.Context
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.settings.infrastructure.PreferenceRepo
import com.kylecorry.trail_sense.shared.preferences.AlertModePreference

class WaterBoilTimerPreferences(context: Context) : PreferenceRepo(context) {

    var alertMode by AlertModePreference(
        cache,
        null,
        getString(R.string.pref_water_boil_timer_use_alarm)
    )

}

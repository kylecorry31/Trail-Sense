package com.kylecorry.trail_sense.tools.waterpurification.infrastructure

import android.content.Context
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.settings.infrastructure.PreferenceRepo
import com.kylecorry.trail_sense.shared.preferences.AlertModePreference
import java.time.Instant

class WaterBoilTimerPreferences(context: Context) : PreferenceRepo(context) {

    var alertMode by AlertModePreference(
        cache,
        null,
        getString(R.string.pref_water_boil_timer_use_alarm)
    )

    var timerEnd: Instant?
        get() = cache.getInstant(TIMER_END_KEY)
        set(value) {
            if (value == null) {
                cache.remove(TIMER_END_KEY)
            } else {
                cache.putInstant(TIMER_END_KEY, value)
            }
        }

    companion object {
        private const val TIMER_END_KEY = "water_purification_start_time"
    }
}

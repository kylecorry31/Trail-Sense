package com.kylecorry.trail_sense.tools.metaldetector.infrastructure

import android.content.Context
import com.kylecorry.andromeda.preferences.BooleanPreference
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.settings.infrastructure.PreferenceRepo

class MetalDetectorPreferences(context: Context) : PreferenceRepo(context) {

    var isMetalAudioEnabled by BooleanPreference(
        cache,
        context.getString(R.string.pref_use_metal_audio),
        false
    )
    var isMetalVibrationDisabled by BooleanPreference(
        cache,
        context.getString(R.string.pref_no_use_metal_vibration),
        false
    )
}

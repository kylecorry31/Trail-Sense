package com.kylecorry.trail_sense.tools.field_guide.ui

import android.os.Bundle
import com.kylecorry.andromeda.fragments.AndromedaPreferenceFragment
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.preferences.setOptions
import com.kylecorry.trail_sense.tools.field_guide.infrastructure.FieldGuideNameDisplay

class FieldGuideSettingsFragment : AndromedaPreferenceFragment() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.field_guide_preferences, rootKey)

        val names = mapOf(
            FieldGuideNameDisplay.Common to getString(R.string.common_name),
            FieldGuideNameDisplay.Scientific to getString(R.string.scientific_name),
            FieldGuideNameDisplay.Both to getString(R.string.both_names)
        )
        list(R.string.pref_field_guide_name_display)?.setOptions(names) { it.id.toString() }
    }
}

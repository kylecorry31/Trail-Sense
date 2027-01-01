package com.kylecorry.trail_sense.shared.map_layers.preferences.ui

import android.os.Bundle
import androidx.preference.PreferenceGroup
import androidx.recyclerview.widget.LinearLayoutManager
import com.kylecorry.andromeda.fragments.AndromedaPreferenceFragment
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.MainActivity

class MapLayersBottomSheetFragment(
    private val manager: MapLayerPreferenceManager,
    private val activity: MainActivity
) :
    AndromedaPreferenceFragment() {
    override fun onCreatePreferences(
        savedInstanceState: Bundle?,
        rootKey: String?
    ) {
        setPreferencesFromResource(R.xml.empty_preferences, rootKey)
        manager.onScrollToTop = {
            listView?.scrollToPosition(0)
        }
        manager.onLayerDropped = { header, offset ->
            val list = listView
            list.post {
                val adapter = list.adapter as? PreferenceGroup.PreferencePositionCallback ?: return@post
                val position = adapter.getPreferenceAdapterPosition(header)
                if (position >= 0) {
                    (list.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(position, offset)
                }
            }
        }
        manager.populatePreferences(preferenceScreen, activity)
    }
}

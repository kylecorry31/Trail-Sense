package com.kylecorry.trail_sense.shared.map_layers.preferences.ui

import android.content.Context
import android.widget.ImageView
import android.widget.TextView
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.extensions.bindDragHandle

class LayerHeaderPreference(
    context: Context,
    private val position: Int,
    private val count: Int,
    private val onDragging: (Boolean) -> Unit,
    private val move: (Int, Int?) -> Unit
) : Preference(context) {

    var isExpanded: Boolean = false
        set(value) {
            field = value
            notifyChanged()
        }

    var isLayerEnabled: Boolean = true
        set(value) {
            field = value
            notifyChanged()
        }

    init {
        layoutResource = R.layout.preference_layer_header
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        holder.itemView.setOnClickListener {
            onPreferenceClickListener?.onPreferenceClick(this)
        }

        holder.findViewById(R.id.drag_handle)?.bindDragHandle(
            position,
            count,
            context.getString(R.string.move_layer_up),
            context.getString(R.string.move_layer_down),
            onDragging,
            move
        )
        val dropdown = holder.findViewById(R.id.layer_dropdown) as? ImageView

        dropdown?.setImageResource(
            if (isExpanded) R.drawable.ic_drop_down_expanded else R.drawable.ic_drop_down
        )

        val title = holder.findViewById(android.R.id.title) as? TextView
        title?.alpha = if (isLayerEnabled) {
            1f
        } else {
            0.4f
        }
    }
}

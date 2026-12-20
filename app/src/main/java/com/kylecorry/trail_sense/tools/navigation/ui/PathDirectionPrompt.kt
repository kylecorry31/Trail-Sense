package com.kylecorry.trail_sense.tools.navigation.ui

import android.content.Context
import android.view.View
import com.google.android.material.button.MaterialButton
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.tools.paths.domain.PathDirection
import com.kylecorry.trail_sense.tools.paths.ui.setRecommended

object PathDirectionPrompt {

    fun show(context: Context, title: String, recommended: PathDirection?, onPick: (PathDirection) -> Unit) {
        val view = View.inflate(context, R.layout.view_path_direction_prompt, null)
        val dialog = Alerts.dialog(context, title, contentView = view, okText = null)

        fun bind(buttonId: Int, direction: PathDirection) {
            val button = view.findViewById<MaterialButton>(buttonId)
            button.setRecommended(direction == recommended)
            button.setOnClickListener {
                dialog.dismiss()
                onPick(direction)
            }
        }

        bind(R.id.path_direction_to_start, PathDirection.ToStart)
        bind(R.id.path_direction_to_end, PathDirection.ToEnd)
    }
}

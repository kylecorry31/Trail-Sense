package com.kylecorry.trail_sense.tools.offline_maps.ui.photo_maps

import android.content.Context
import android.util.AttributeSet
import android.widget.Button
import android.widget.CompoundButton
import android.widget.FrameLayout
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import com.kylecorry.trail_sense.shared.views.Toolbar
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.Units
import com.kylecorry.trail_sense.tools.paths.domain.PathEditState


class MapDistanceSheet(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {

    private val formatter by lazy { FormatService.getInstance(context) }

    var cancelListener: (() -> Unit)? = null
    var undoListener: (() -> Unit)? = null
    var redoListener: (() -> Unit)? = null
    var savePathListener: (() -> Unit)? = null
    var snapToTrailMapListener: ((Boolean) -> Unit)? = null

    private val snap: CompoundButton
    private val toolbar: Toolbar
    private val undoButton: Button
    private val redoButton: Button
    private val hint: TextView
    private val savePathButton: Button

    init {
        inflate(context, R.layout.view_map_distance_sheet, this)
        toolbar = findViewById(R.id.map_distance_title)
        toolbar.rightButton.setOnClickListener {
            cancelListener?.invoke()
        }

        undoButton = findViewById(R.id.undo_btn)
        undoButton.setOnClickListener {
            undoListener?.invoke()
        }

        redoButton = findViewById(R.id.redo_btn)
        redoButton.setOnClickListener {
            redoListener?.invoke()
        }

        hint = findViewById(R.id.map_distance_hint)

        snap = findViewById(R.id.snap_to_trail_map)
        snap.setOnCheckedChangeListener { _, isChecked -> snapToTrailMapListener?.invoke(isChecked) }

        savePathButton = findViewById(R.id.create_path_btn)
        savePathButton.setOnClickListener {
            savePathListener?.invoke()
        }

        setEditState(PathEditState(canUndo = false, canRedo = false, hasSelection = false))
    }

    fun setEditState(state: PathEditState) {
        undoButton.isEnabled = state.canUndo
        redoButton.isEnabled = state.canRedo
        hint.setText(if (state.hasSelection) R.string.path_edit_hint_selected else R.string.path_edit_hint)
    }

    fun setSaveButtonText(@StringRes text: Int) {
        savePathButton.setText(text)
    }

    fun setSnapToTrailMap(isAvailable: Boolean, isEnabled: Boolean) {
        snap.isVisible = isAvailable
        snap.isChecked = isEnabled
    }

    fun setDistance(distance: Distance) {
        toolbar.subtitle.text =
            formatter.formatDistance(distance, Units.getDecimalPlaces(distance.units), false)
    }

    fun show() {
        isVisible = true
    }

    fun hide() {
        isVisible = false
    }
}

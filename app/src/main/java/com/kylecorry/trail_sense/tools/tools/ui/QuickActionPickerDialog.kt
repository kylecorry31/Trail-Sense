package com.kylecorry.trail_sense.tools.tools.ui

import android.app.Dialog
import android.os.Bundle
import android.widget.ImageButton
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.kylecorry.andromeda.list.ListView
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.ListItemQuickActionBinding
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import java.util.Collections

class QuickActionPickerDialog : DialogFragment() {

    private val selected = arrayListOf<Int>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val saved = savedInstanceState?.getIntegerArrayList("selected")
        val ids = saved ?: UserPreferences(requireContext()).toolQuickActions
        selected.addAll(ids.distinct())
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putIntegerArrayList("selected", ArrayList(selected))
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val builder = MaterialAlertDialogBuilder(requireContext())
        val view = RecyclerView(builder.context)
        view.id = R.id.quick_action_picker
        QuickActionList(view, selected).refresh()
        return builder
            .setTitle(R.string.quick_actions)
            .setView(view)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                UserPreferences(requireContext()).toolQuickActions = selected.toList()
            }
            .create()
    }

    private class QuickActionList(
        private val view: RecyclerView,
        private val selected: MutableList<Int>
    ) {
        private val actions = Tools.getQuickActions(view.context)
            .filterNot { it.id == Tools.QUICK_ACTION_NONE }
            .associate { it.id to it.name }
        private val list = ListView<IndexedValue<Int>>(
            view,
            R.layout.list_item_quick_action,
            { it.value.toLong() }
        ) { row, (position, id) ->
            bind(ListItemQuickActionBinding.bind(row), position, id)
        }

        init {
            selected.retainAll(actions.keys)
        }

        fun refresh() {
            val available = actions.keys - selected.toSet()
            list.setData((selected + available).withIndex().toList())
        }

        private fun bind(binding: ListItemQuickActionBinding, position: Int, id: Int) {
            val isSelected = position < selected.size
            binding.divider.isVisible = isSelected && position > 0
            binding.section.isVisible = position == 0 || position == selected.size
            binding.section.setText(
                if (isSelected) R.string.selected_quick_actions else R.string.available_quick_actions
            )
            binding.action.text = actions.getValue(id)
            binding.action.isChecked = isSelected
            binding.action.setOnClickListener {
                if (!selected.remove(id)) {
                    selected.add(id)
                }
                refresh()
            }
            binding.arrows.isVisible = isSelected
            if (isSelected) {
                bindArrow(binding.moveUp, id, -1, R.string.move_quick_action_up)
                bindArrow(binding.moveDown, id, 1, R.string.move_quick_action_down)
            }
        }

        private fun bindArrow(button: ImageButton, id: Int, step: Int, description: Int) {
            button.contentDescription = view.context.getString(description, actions.getValue(id))
            button.isEnabled = selected.indexOf(id) + step in selected.indices
            button.alpha = if (button.isEnabled) 1f else 0.4f
            button.setOnClickListener {
                val index = selected.indexOf(id)
                val destination = index + step
                if (index >= 0 && destination in selected.indices) {
                    Collections.swap(selected, index, destination)
                    refresh()
                    view.scrollToPosition(destination)
                }
            }
        }
    }
}

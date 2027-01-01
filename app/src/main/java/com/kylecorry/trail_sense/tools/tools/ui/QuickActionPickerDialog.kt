package com.kylecorry.trail_sense.tools.tools.ui

import android.app.Dialog
import android.os.Bundle
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.kylecorry.andromeda.list.ListView
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.ListItemQuickActionBinding
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.extensions.bindDragHandle
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools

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
        private data class Row(val id: Int?, val position: Int, val selectedCount: Int) {
            val isSelected = position < selectedCount
            val key = id?.toLong() ?: if (isSelected) Long.MIN_VALUE else Long.MAX_VALUE
        }

        private val list = ListView<Row>(
            view,
            R.layout.list_item_quick_action,
            { it.key }
        ) { view, row ->
            bind(ListItemQuickActionBinding.bind(view), row)
        }

        init {
            selected.retainAll(actions.keys)
        }

        fun refresh() {
            val available = actions.keys - selected.toSet()
            val rows = buildList {
                if (selected.isNotEmpty()) add(Row(null, 0, selected.size))
                selected.forEachIndexed { index, id -> add(Row(id, index, selected.size)) }
                if (available.isNotEmpty()) add(Row(null, selected.size, selected.size))
                available.forEachIndexed { index, id -> add(Row(id, selected.size + index, selected.size)) }
            }
            list.setData(rows)
        }

        private fun bind(binding: ListItemQuickActionBinding, row: Row) {
            val (id, position) = row
            val isSelected = row.isSelected
            binding.divider.isVisible = id != null && isSelected && position > 0
            binding.section.isVisible = id == null
            binding.actionRow.isVisible = id != null
            binding.dragHandle.isVisible = id != null && isSelected
            if (id == null) {
                binding.section.setText(
                    if (isSelected) R.string.selected_quick_actions else R.string.available_quick_actions
                )
                return
            }
            binding.action.text = actions.getValue(id)
            binding.action.isChecked = isSelected
            binding.action.setOnClickListener {
                if (!selected.remove(id)) {
                    selected.add(id)
                }
                refresh()
            }
            if (isSelected) {
                binding.dragHandle.bindDragHandle(
                    position,
                    selected.size,
                    view.context.getString(R.string.move_quick_action_up, actions.getValue(id)),
                    view.context.getString(R.string.move_quick_action_down, actions.getValue(id))
                ) { destination, _ ->
                    selected.add(destination, selected.removeAt(position))
                    refresh()
                }
            }
        }
    }
}

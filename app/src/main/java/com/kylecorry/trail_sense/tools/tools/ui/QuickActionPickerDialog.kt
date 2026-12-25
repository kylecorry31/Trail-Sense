package com.kylecorry.trail_sense.tools.tools.ui

import android.app.Dialog
import android.os.Bundle
import android.widget.ImageButton
import androidx.core.os.bundleOf
import androidx.core.text.buildSpannedString
import androidx.core.text.color
import androidx.core.text.scale
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.list.ListView
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.ListItemQuickActionBinding
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolQuickAction
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.tools.quickactions.HoldQuickActions
import java.util.Collections

class QuickActionPickerDialog : DialogFragment() {

    private val selected = arrayListOf<Int>()

    private val isForHold: Boolean
        get() = arguments?.getBoolean(ARG_IS_FOR_HOLD) == true

    private var savedActions: List<Int>
        get() {
            val prefs = UserPreferences(requireContext())
            return if (isForHold) prefs.holdQuickActions else prefs.toolQuickActions
        }
        set(value) {
            val prefs = UserPreferences(requireContext())
            if (isForHold) {
                prefs.holdQuickActions = value
            } else {
                prefs.toolQuickActions = value
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val saved = savedInstanceState?.getIntegerArrayList("selected")
        val ids = saved ?: savedActions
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
        val list = if (isForHold) {
            val available = HoldQuickActions.getAvailable(requireContext())
            QuickActionList(view, selected, available, holdPositions)
        } else {
            QuickActionList(view, selected, Tools.getQuickActions(requireContext()))
        }
        list.refresh()
        return builder
            .setTitle(if (isForHold) R.string.hold_bottom_bar else R.string.quick_actions)
            .setView(view)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                savedActions = selected.toList()
                parentFragmentManager.setFragmentResult(RESULT_KEY, Bundle.EMPTY)
            }
            .create()
    }

    private class QuickActionList(
        private val view: RecyclerView,
        private val selected: MutableList<Int>,
        quickActions: List<ToolQuickAction>,
        private val positions: List<Int>? = null
    ) {
        private val actions = quickActions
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
            binding.instructions.isVisible = position == 0 && positions != null
            binding.section.isVisible = position == 0 || position == selected.size
            binding.section.setText(
                if (isSelected) R.string.selected_quick_actions else R.string.available_quick_actions
            )
            binding.action.text = getLabel(position, id)
            binding.action.isChecked = isSelected
            binding.action.isEnabled = isSelected || positions == null || selected.size < positions.size
            binding.action.alpha = if (binding.action.isEnabled) 1f else DISABLED_ALPHA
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

        private fun getLabel(position: Int, id: Int): CharSequence {
            val name = actions.getValue(id)
            val order = positions?.getOrNull(position)
            if (order == null || position >= selected.size) {
                return name
            }
            return buildSpannedString {
                appendLine(name)
                scale(0.85f) {
                    color(Resources.androidTextColorSecondary(view.context)) {
                        append(view.context.getString(order))
                    }
                }
            }
        }

        private fun bindArrow(button: ImageButton, id: Int, step: Int, description: Int) {
            button.contentDescription = view.context.getString(description, actions.getValue(id))
            button.isEnabled = selected.indexOf(id) + step in selected.indices
            button.alpha = if (button.isEnabled) 1f else DISABLED_ALPHA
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

    companion object {
        const val RESULT_KEY = "quick-actions-picked"
        private const val ARG_IS_FOR_HOLD = "is_for_hold"
        private const val DISABLED_ALPHA = 0.4f

        private val holdPositions = listOf(
            R.string.hold_quick_action_first,
            R.string.hold_quick_action_second,
            R.string.hold_quick_action_third
        )

        fun forHold(): QuickActionPickerDialog {
            return QuickActionPickerDialog().apply {
                arguments = bundleOf(ARG_IS_FOR_HOLD to true)
            }
        }
    }
}

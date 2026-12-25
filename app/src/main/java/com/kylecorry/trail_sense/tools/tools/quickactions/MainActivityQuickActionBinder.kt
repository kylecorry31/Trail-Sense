package com.kylecorry.trail_sense.tools.tools.quickactions

import android.view.LayoutInflater
import androidx.fragment.app.Fragment
import androidx.lifecycle.LifecycleOwner
import androidx.navigation.fragment.findNavController
import com.google.android.flexbox.FlexboxLayout
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.ViewLabeledQuickActionBinding
import com.kylecorry.trail_sense.databinding.ViewQuickActionSheetBinding
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.quickactions.IQuickActionBinder
import com.kylecorry.trail_sense.shared.quickactions.QuickActionFactory
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolQuickAction
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools

class MainActivityQuickActionBinder(
    private val fragment: Fragment,
    private val binding: ViewQuickActionSheetBinding,
    private val lifecycleOwner: LifecycleOwner,
    private val onRun: (ToolQuickAction) -> Unit
) : IQuickActionBinder {

    private val context = binding.root.context
    private val prefs = UserPreferences(context)
    private val quickActions = Tools.getQuickActions(context).associateBy { it.id }
    private val factory = QuickActionFactory()

    override fun bind() {
        val currentNavId = fragment.findNavController().currentDestination?.id ?: 0
        val openTools = Tools.getOpenTools(context, currentNavId)

        val alwaysRecommended = listOf(
            Tools.QUICK_ACTION_USER_GUIDE,
            Tools.QUICK_ACTION_SETTINGS
        )

        val openToolQuickActions = openTools
            .flatMap { it.quickActions }
            .map { it.id }
            .filterNot { it in alwaysRecommended }
            .sorted()

        binding.openToolName.text = openTools.firstOrNull()?.name ?: context.getString(R.string.tools)
        bindActions(
            binding.recommendedQuickActions,
            (openToolQuickActions + alwaysRecommended).distinct()
        )
        bindActions(binding.quickActions, prefs.toolQuickActions)

        binding.holdQuickActionsSummary.text = HoldQuickActions.getActions(context, currentNavId)
            .joinToString { it.name }
            .ifEmpty { context.getString(R.string.no_quick_actions_selected) }
    }

    private fun bindActions(container: FlexboxLayout, ids: List<Int>) {
        container.removeAllViews()
        ids.mapNotNull { quickActions[it] }.forEach { quickAction ->
            val item = ViewLabeledQuickActionBinding.inflate(
                LayoutInflater.from(context),
                container,
                false
            )
            item.quickActionName.text = quickAction.name
            (item.root.layoutParams as FlexboxLayout.LayoutParams).flexBasisPercent =
                1f / getColumnCount()
            container.addView(item.root)
            factory
                .create(
                    quickAction.id,
                    LabeledQuickActionView(item) { onRun(quickAction) },
                    fragment
                )
                .bind(lifecycleOwner)
        }
    }

    private fun getColumnCount(): Int {
        val configuration = context.resources.configuration
        val columnWidth = MIN_COLUMN_WIDTH_DP * configuration.fontScale.coerceAtLeast(1f)
        val availableWidth = configuration.screenWidthDp.coerceAtMost(MAX_SHEET_WIDTH_DP)
        return (availableWidth / columnWidth).toInt().coerceAtLeast(1)
    }

    companion object {
        private const val MIN_COLUMN_WIDTH_DP = 90
        private const val MAX_SHEET_WIDTH_DP = 640
    }
}

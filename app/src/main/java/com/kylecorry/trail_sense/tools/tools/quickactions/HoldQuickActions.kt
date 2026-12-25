package com.kylecorry.trail_sense.tools.tools.quickactions

import android.content.Context
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolQuickAction
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolQuickActionType
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools

object HoldQuickActions {

    private const val FIXED_ACTIONS = 2

    private val actionsShownForEveryTool = listOf(
        Tools.QUICK_ACTION_USER_GUIDE,
        Tools.QUICK_ACTION_SETTINGS
    )

    fun getAvailable(context: Context): List<ToolQuickAction> {
        return Tools.getQuickActions(context).filter {
            it.id != Tools.QUICK_ACTION_NONE && it.type != ToolQuickActionType.Hold
        }
    }

    fun getActions(context: Context, currentNavId: Int): List<ToolQuickAction> {
        val available = getAvailable(context).associateBy { it.id }
        val picks = UserPreferences(context).holdQuickActions.filter { it in available }
        val openToolActions = Tools.getOpenTools(context, currentNavId)
            .flatMap { it.quickActions }
            .map { it.id }
            .filter { it in available && it !in actionsShownForEveryTool }
        return selectActions(picks, openToolActions).map { available.getValue(it) }
    }

    fun selectActions(picks: List<Int>, openToolActions: List<Int>): List<Int> {
        val fixed = picks.take(FIXED_ACTIONS)
        val last = openToolActions.firstOrNull { it !in fixed } ?: picks.getOrNull(FIXED_ACTIONS)
        return fixed + listOfNotNull(last)
    }
}

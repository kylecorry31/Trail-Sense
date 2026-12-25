package com.kylecorry.trail_sense.tools.tools.quickactions

import android.graphics.Rect
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.PopupWindow
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.navigation.fragment.findNavController
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.ListItemHoldQuickActionBinding
import com.kylecorry.trail_sense.databinding.ViewQuickActionHoldMenuBinding
import com.kylecorry.trail_sense.main.MainActivity
import com.kylecorry.trail_sense.main.theme.applyNightModeFilter
import com.kylecorry.trail_sense.shared.CustomUiUtils
import com.kylecorry.trail_sense.shared.quickactions.QuickActionFactory
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolQuickAction
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolQuickActionType
import com.kylecorry.trail_sense.tools.tools.ui.QuickActionPickerDialog
import kotlin.math.hypot

class QuickActionHoldMenu(
    private val activity: MainActivity,
    private val bottomNavigation: View
) {

    private var popup: PopupWindow? = null
    private var actionLifecycle: ActionLifecycle? = null
    private val items = mutableListOf<View>()
    private var allQuickActionsItem: View? = null

    private var isWaitingForChange = false
    private var hasMoved = false
    private var startX = 0f
    private var startY = 0f

    private val margin = Resources.dp(activity, 8f).toInt()
    private val moveDistance = Resources.dp(activity, 24f)

    fun show(tab: View) {
        close()
        val screen = activity.getFragment()
        if (screen == null) {
            Alerts.toast(activity, activity.getString(R.string.quick_actions_are_unavailable))
            return
        }

        val binding = ViewQuickActionHoldMenuBinding.inflate(LayoutInflater.from(activity))
        binding.root.applyNightModeFilter()
        ViewCompat.setAccessibilityPaneTitle(
            binding.root,
            activity.getString(R.string.quick_actions)
        )
        allQuickActionsItem = binding.allQuickActions
        addItem(binding.allQuickActions) { activity.openQuickActions() }
        addItem(binding.editHoldQuickActions) {
            QuickActionPickerDialog.forHold().show(activity.supportFragmentManager, null)
        }
        bindActions(binding.holdQuickActions, screen)
        showPopup(binding.root, tab)
    }

    fun close() {
        isWaitingForChange = false
        popup?.dismiss()
        releaseActions()
    }

    fun onBottomNavigationTouch(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                hasMoved = false
                startX = event.rawX
                startY = event.rawY
            }

            MotionEvent.ACTION_MOVE -> slideTo(event.rawX, event.rawY)

            MotionEvent.ACTION_UP -> endSlide(event.rawX, event.rawY)

            MotionEvent.ACTION_CANCEL -> popup?.dismiss()
        }
    }

    private fun slideTo(x: Float, y: Float) {
        if (popup == null) {
            return
        }
        hasMoved = hasMoved || hypot(x - startX, y - startY) > moveDistance
        val selected = getItemAt(x, y)
        if (selected != null && !selected.isSelected) {
            selected.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        items.forEach { it.isSelected = it == selected }
    }

    private fun endSlide(x: Float, y: Float) {
        val popup = popup ?: return
        val item = getItemAt(x, y)
        if (item != null) {
            item.performClick()
        } else if (hasMoved) {
            popup.dismiss()
        }
    }

    private fun getItemAt(x: Float, y: Float): View? {
        val location = IntArray(2)
        popup?.contentView?.getLocationOnScreen(location)
        if (y < location[1]) {
            return allQuickActionsItem
        }

        val bounds = Rect()
        return items.firstOrNull {
            it.getLocationOnScreen(location)
            bounds.set(location[0], location[1], location[0] + it.width, location[1] + it.height)
            it.isVisible && bounds.contains(x.toInt(), y.toInt())
        }
    }

    private fun addItem(view: View, waitsForChange: Boolean = false, onRun: () -> Unit) {
        items.add(view)
        view.setOnClickListener {
            isWaitingForChange = waitsForChange
            popup?.dismiss()
            onRun()
        }
    }

    private fun bindActions(container: ViewGroup, screen: Fragment) {
        val lifecycle = ActionLifecycle()
        actionLifecycle = lifecycle
        val currentNavId = screen.findNavController().currentDestination?.id ?: 0
        val factory = QuickActionFactory()

        HoldQuickActions.getActions(activity, currentNavId).reversed().forEach { quickAction ->
            val item = ListItemHoldQuickActionBinding.inflate(
                LayoutInflater.from(activity),
                container,
                true
            )
            val view = HoldQuickActionView(item, quickAction)
            factory.create(quickAction.id, view, screen).bind(lifecycle)
            val isToggle = quickAction.type == ToolQuickActionType.Toggle
            addItem(item.root, waitsForChange = isToggle) {
                if (isToggle) {
                    view.onStateChanged = { showChange(screen, quickAction, it) }
                }
                view.run()
            }
        }
        lifecycle.start()
    }

    private fun showChange(screen: Fragment, quickAction: ToolQuickAction, isOn: Boolean) {
        if (screen.view == null || (isOn && quickAction.showsMessageWhenTurnedOn)) {
            return
        }
        val message = if (isOn) R.string.quick_action_turned_on else R.string.quick_action_turned_off
        CustomUiUtils.snackbar(screen, activity.getString(message, quickAction.name))
    }

    private fun showPopup(content: View, tab: View) {
        val navigationLocation = IntArray(2)
        bottomNavigation.getLocationInWindow(navigationLocation)
        val tabLocation = IntArray(2)
        tab.getLocationInWindow(tabLocation)

        val fontScale = activity.resources.configuration.fontScale.coerceAtLeast(1f)
        val maxWidth = bottomNavigation.width - 2 * margin
        val maxHeight = navigationLocation[1] - 2 * margin
        val width = Resources.dp(activity, WIDTH_DP * fontScale).toInt().coerceAtMost(maxWidth)
        content.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(maxHeight, View.MeasureSpec.AT_MOST)
        )
        val height = content.measuredHeight

        val left = navigationLocation[0] + margin
        val x = (tabLocation[0] + tab.width / 2 - width / 2)
            .coerceIn(left, left + maxWidth - width)
        val y = navigationLocation[1] - margin - height

        popup = PopupWindow(content, width, height, true).apply {
            setBackgroundDrawable(
                AppCompatResources.getDrawable(
                    activity,
                    R.drawable.quick_action_hold_menu_background
                )
            )
            elevation = Resources.dp(activity, 8f)
            setOnDismissListener {
                popup = null
                items.clear()
                allQuickActionsItem = null
                // WHY: The change can wait on a permission prompt or a service, so a toggle stays bound until then
                if (!isWaitingForChange) {
                    releaseActions()
                }
            }
            showAtLocation(bottomNavigation, Gravity.TOP or Gravity.LEFT, x, y)
        }
    }

    private fun releaseActions() {
        actionLifecycle?.end()
        actionLifecycle = null
    }

    private class ActionLifecycle : LifecycleOwner {
        private val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle = registry

        fun start() {
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun end() {
            registry.currentState = Lifecycle.State.DESTROYED
        }
    }

    companion object {
        private const val WIDTH_DP = 250f
    }
}

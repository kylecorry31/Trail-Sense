package com.kylecorry.trail_sense.tools

import android.graphics.Point
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.click
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickOk
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasTextsInOrder
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isNotVisible
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isTrue
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isVisible
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.string
import com.kylecorry.trail_sense.test_utils.ManualLaunch
import com.kylecorry.trail_sense.test_utils.TestUtils
import com.kylecorry.trail_sense.test_utils.TestUtils.backIfPossible
import com.kylecorry.trail_sense.test_utils.TestUtils.context
import com.kylecorry.trail_sense.test_utils.TestUtils.device
import com.kylecorry.trail_sense.test_utils.TestUtils.waitFor
import com.kylecorry.trail_sense.test_utils.ToolTestBase
import com.kylecorry.trail_sense.test_utils.views.quickAction
import com.kylecorry.trail_sense.test_utils.views.quickActionName
import com.kylecorry.trail_sense.test_utils.views.view
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeFalse
import org.junit.Test

class QuickActionHoldTest : ToolTestBase(0L) {

    private val settingsTab: Point
        get() = view(R.id.action_settings).uiObject.visibleCenter

    @Test
    fun holdingATabListsTheActionsWithoutOpeningTheTab() {
        hold(settingsTab)

        hasActions(
            Tools.QUICK_ACTION_CREATE_BEACON,
            Tools.QUICK_ACTION_BACKTRACK,
            Tools.QUICK_ACTION_FLASHLIGHT
        )
        backIfPossible()
        isNotVisible(R.id.quick_action_hold_menu)
        isVisible(R.id.tools)

        hold(settingsTab)
        click(R.id.all_quick_actions)
        isVisible(R.id.quick_actions_sheet)
    }

    @Test
    @ManualLaunch
    fun slidingRunsOrCancelsAnAction() {
        assumeFalse(isStagingBuild)
        relaunchTool {
            UserPreferences(context).holdQuickActions = listOf(Tools.QUICK_ACTION_WHITE_NOISE)
        }

        hold(settingsTab)
        val action = waitFor {
            quickAction(Tools.QUICK_ACTION_WHITE_NOISE, R.id.quick_action_hold_menu).uiObject.visibleCenter
        }
        backIfPossible()
        isNotVisible(R.id.quick_action_hold_menu)

        holdAndSlide(settingsTab, Point(device.displayWidth - 10, action.y))
        isNotVisible(R.id.quick_action_hold_menu)
        assertEquals(false, TestUtils.isPlayingMusic())

        holdAndSlide(settingsTab, action)
        val name = quickActionName(Tools.QUICK_ACTION_WHITE_NOISE)
        hasText(string(R.string.quick_action_turned_on, name))
        isTrue { TestUtils.isPlayingMusic() }
        isVisible(R.id.tools)

        holdAndSlide(settingsTab, action)
        hasText(string(R.string.quick_action_turned_off, name))
    }

    @Test
    fun slidingPastTheActionsOpensTheSheet() {
        holdAndSlide(settingsTab, Point(settingsTab.x, device.displayHeight / 4))
        isVisible(R.id.quick_actions_sheet)
    }

    @Test
    fun canChooseTheActions() {
        assumeFalse(isStagingBuild)
        hold(settingsTab)
        click(R.id.edit_hold_quick_actions)
        click(quickActionName(Tools.QUICK_ACTION_BACKTRACK))
        clickOk()
        isNotVisible(R.id.quick_action_picker)

        assertEquals(
            listOf(Tools.QUICK_ACTION_FLASHLIGHT, Tools.QUICK_ACTION_CREATE_BEACON),
            UserPreferences(context).holdQuickActions
        )
        hold(settingsTab)
        hasActions(Tools.QUICK_ACTION_CREATE_BEACON, Tools.QUICK_ACTION_FLASHLIGHT)
    }

    @Test
    fun swipingUpFromATabOpensTheSheetWithoutOpeningTheTab() {
        device.swipe(settingsTab.x, settingsTab.y, settingsTab.x, settingsTab.y - 300, 10)
        isVisible(R.id.quick_actions_sheet)
        backIfPossible()
        isNotVisible(R.id.quick_actions_sheet)
        isVisible(R.id.tools)
    }

    @Test
    fun onlySwipingTheHandleOpensTheSheet() {
        val handle = view(R.id.quick_actions_handle).uiObject.visibleCenter
        val handleOverSettingsTab = Point(handle.x - 20, handle.y)

        hold(handleOverSettingsTab)
        isVisible(R.id.quick_action_hold_menu)
        backIfPossible()
        isNotVisible(R.id.quick_action_hold_menu)

        device.swipe(handle.x, handle.y, handle.x, handle.y - 300, 10)
        isVisible(R.id.quick_actions_sheet)
        backIfPossible()
        isNotVisible(R.id.quick_actions_sheet)
        isVisible(R.id.tools)

        device.click(handleOverSettingsTab.x, handleOverSettingsTab.y)
        isNotVisible(R.id.tools)
        isNotVisible(R.id.quick_actions_sheet)
    }

    @Test
    fun screenReadersCanOpenTheListWithoutHolding() {
        scenario.onActivity {
            it.findViewById<View>(R.id.action_settings).performAccessibilityAction(
                AccessibilityNodeInfo.ACTION_LONG_CLICK,
                null
            )
        }

        isVisible(R.id.quick_action_hold_menu)
        click(quickActionName(Tools.QUICK_ACTION_FLASHLIGHT))
        isNotVisible(R.id.quick_action_hold_menu)
        isVisible(R.id.tools)
    }

    private fun hasActions(vararg ids: Int) {
        hasTextsInOrder(R.id.name, ids.map { quickActionName(it) })
    }

    private fun hold(point: Point) {
        holdAndSlide(point, point)
    }

    private fun holdAndSlide(from: Point, to: Point) {
        val downTime = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN, from, downTime)
        SystemClock.sleep(ViewConfiguration.getLongPressTimeout() * 2L)
        for (step in 1..SLIDE_STEPS) {
            val point = Point(
                from.x + (to.x - from.x) * step / SLIDE_STEPS,
                from.y + (to.y - from.y) * step / SLIDE_STEPS
            )
            touch(MotionEvent.ACTION_MOVE, point, downTime)
        }
        touch(MotionEvent.ACTION_UP, to, downTime)
    }

    private fun touch(action: Int, point: Point, downTime: Long) {
        val event = MotionEvent.obtain(
            downTime,
            SystemClock.uptimeMillis(),
            action,
            point.x.toFloat(),
            point.y.toFloat(),
            0
        )
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        InstrumentationRegistry.getInstrumentation().uiAutomation.injectInputEvent(event, true)
        event.recycle()
    }

    companion object {
        private const val SLIDE_STEPS = 10
    }
}

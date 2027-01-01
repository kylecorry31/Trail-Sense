package com.kylecorry.trail_sense.tools

import android.view.ViewGroup
import androidx.core.view.children
import androidx.test.uiautomator.By
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.click
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickOk
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickQuickAction
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.doesNotHaveText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.input
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isNotVisible
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isVisible
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.longClick
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.scrollUntil
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.string
import com.kylecorry.trail_sense.test_utils.ManualLaunch
import com.kylecorry.trail_sense.test_utils.TestUtils.back
import com.kylecorry.trail_sense.test_utils.TestUtils.backIfPossible
import com.kylecorry.trail_sense.test_utils.TestUtils.closeQuickActions
import com.kylecorry.trail_sense.test_utils.TestUtils.context
import com.kylecorry.trail_sense.test_utils.TestUtils.openQuickActions
import com.kylecorry.trail_sense.test_utils.TestUtils.waitFor
import com.kylecorry.trail_sense.test_utils.TestUtils.waitForAppFocus
import com.kylecorry.trail_sense.test_utils.ToolTestBase
import com.kylecorry.trail_sense.test_utils.views.dragTo
import com.kylecorry.trail_sense.test_utils.views.view
import com.kylecorry.trail_sense.test_utils.views.viewWithText
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeFalse
import org.junit.Test

class ToolsTabTest : ToolTestBase(0L) {

    @Test
    fun canPinTools() {
        unpinTheCoreTools()

        longClick(string(R.string.flashlight_title))
        click(string(R.string.pin))

        hasText(string(R.string.flashlight_title), index = 1)

        longClick(string(R.string.flashlight_title))
        click(string(R.string.unpin))
    }

    @Test
    @ManualLaunch
    fun canSortTools() {
        openWithoutPinnedTools()

        hasText(string(R.string.tool_category_signaling))
        hasText(string(R.string.flashlight_title))

        click(R.id.icon, index = 1)
        click(string(R.string.name))
        clickOk()

        hasText(string(R.string.astronomy))
        doesNotHaveText(string(R.string.tool_category_signaling))

        click(R.id.icon, index = 1)
        click(string(R.string.category))
        clickOk()

        hasText(string(R.string.tool_category_signaling))
    }

    @Test
    fun canUseTheQuickActions() {
        clickQuickAction(Tools.QUICK_ACTION_WHISTLE)

        openQuickActions()
        clickQuickAction(Tools.QUICK_ACTION_WHISTLE)
        closeQuickActions()
    }

    @Test
    @ManualLaunch
    fun canReorderQuickActions() {
        assumeFalse(isStagingBuild)
        val prefs = UserPreferences(context)
        relaunchTool {
            prefs.toolQuickActions = listOf(
                Tools.QUICK_ACTION_RULER,
                Tools.QUICK_ACTION_WHISTLE,
                Tools.QUICK_ACTION_LOW_POWER_MODE
            )
        }

        click(R.id.settings_btn)
        scrollUntil {
            click({ view(By.text(string(R.string.tools)).hasAncestor(By.clickable(true))) })
        }
        click(string(R.string.quick_actions), exact = true)
        val first = view(R.id.action).uiObject.visibleBounds
        val second = view(R.id.action, index = 1).uiObject.visibleBounds
        fun assertWhistleAt(y: Int) {
            waitFor {
                val bounds = viewWithText(string(R.string.tool_whistle_title)).uiObject.visibleBounds
                assertEquals(y.toDouble(), bounds.centerY().toDouble(), first.height() * 0.1)
            }
        }
        view(R.id.drag_handle, index = 0).dragTo(view(R.id.drag_handle, index = 2)) {
            assertWhistleAt(first.centerY())
        }
        hasText(R.id.action, string(R.string.tool_whistle_title), index = 0)
        hasText(R.id.action, string(R.string.tool_ruler_title), index = 2)
        view(R.id.drag_handle, index = 2).dragTo(view(R.id.drag_handle, index = 0)) {
            assertWhistleAt(second.centerY())
        }
        hasText(R.id.action, string(R.string.tool_ruler_title), index = 0)
        view(R.id.drag_handle, index = 1).dragTo(view(R.id.drag_handle, index = 2))
        hasText(R.id.action, string(R.string.tool_whistle_title), index = 2)
        click(string(R.string.tool_ruler_title), exact = true)
        scrollUntil { click(string(R.string.backtrack), exact = true) }
        clickOk()
        isNotVisible(R.id.quick_action_picker)

        val expected = listOf(
            Tools.QUICK_ACTION_LOW_POWER_MODE,
            Tools.QUICK_ACTION_WHISTLE,
            Tools.QUICK_ACTION_BACKTRACK
        )
        assertEquals(expected, prefs.toolQuickActions)

        click(string(R.string.quick_actions), exact = true)
        hasText(R.id.action, string(R.string.tool_whistle_title), index = 1)
        view(R.id.drag_handle, index = 1).dragTo(view(R.id.drag_handle, index = 0))
        hasText(R.id.action, string(R.string.tool_whistle_title), index = 0)
        click(string(android.R.string.cancel))
        isNotVisible(R.id.quick_action_picker)
        assertEquals(expected, prefs.toolQuickActions)
        waitForAppFocus()
        back()
        back()
        isVisible(R.id.tools)

        assertQuickActionOrder(R.id.fragment_holder, expected)
        openQuickActions()
        assertQuickActionOrder(R.id.quick_actions_sheet, expected)
        closeQuickActions()
    }

    private fun assertQuickActionOrder(containerId: Int, expected: List<Int>) {
        scenario.onActivity { activity ->
            val container = activity.findViewById<ViewGroup>(containerId)
            val actions = container.findViewById<ViewGroup>(R.id.quick_actions)
            assertEquals(
                expected.map { "quick_action_$it" },
                actions.children.map { it.contentDescription.toString() }.toList()
            )
        }
    }

    @Test
    @ManualLaunch
    fun canSearchOpenAndConfigureTools() {
        openWithoutPinnedTools()

        input(R.id.tool_searchbox, "Sett")
        hasText(string(R.string.settings))
        input(R.id.tool_searchbox, "")
        hasText(string(R.string.flashlight_title))

        click(string(R.string.flashlight_title))
        isVisible(R.id.screen_flashlight_btn)
        back()
        isVisible(R.id.tools)

        longClick(string(R.string.flashlight_title))
        click(string(R.string.tool_user_guide_title))
        hasText("SOS")
        backIfPossible()

        longClick(string(R.string.flashlight_title))
        click(string(R.string.settings))
        hasText(string(R.string.pref_flashlight_control_screen_with_volume_title))
        back()
        isVisible(R.id.tools)

        click(R.id.settings_btn)
        hasText(string(R.string.general))
        back()
    }

    private fun openWithoutPinnedTools() {
        assumeFalse(isStagingBuild)
        relaunchTool { UserPreferences(context).toolPinnedIds = emptyList() }
    }

    private fun unpinTheCoreTools() {
        hasText(string(R.string.pinned))

        click(R.id.icon)
        hasText(string(android.R.string.ok))
        click(string(R.string.astronomy))
        if (Tools.isToolAvailable(context, Tools.WEATHER)) {
            click(string(R.string.weather))
        }
        click(string(R.string.navigation))
        click(string(R.string.tool_user_guide_title))
        clickOk()

        doesNotHaveText(string(R.string.astronomy))
    }

}

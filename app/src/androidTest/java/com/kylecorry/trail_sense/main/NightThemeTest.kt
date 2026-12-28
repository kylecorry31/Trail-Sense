package com.kylecorry.trail_sense.main

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.click
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickQuickAction
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickRightToolbarButton
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isVisible
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.string
import com.kylecorry.trail_sense.test_utils.TestUtils
import com.kylecorry.trail_sense.test_utils.TestUtils.back
import com.kylecorry.trail_sense.test_utils.TestUtils.context
import com.kylecorry.trail_sense.test_utils.TestUtils.waitFor
import com.kylecorry.trail_sense.test_utils.ToolTestBase
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Test

class NightThemeTest : ToolTestBase(Tools.BEACONS) {

    override fun seedData() {
        UserPreferences(context).theme = UserPreferences.Theme.Night
    }

    @Before
    fun skipStagingBuild() {
        assumeFalse(isStagingBuild)
    }

    @Test
    fun menusAndDialogsAreRed() {
        hasText(R.id.beacon_title, string(R.string.beacons))
        assertOnlyRed()

        clickRightToolbarButton(R.id.beacon_title)
        hasText(string(R.string.export))
        assertOnlyRed()

        click(string(R.string.export))
        hasText(string(android.R.string.cancel))
        assertOnlyRed()
    }

    @Test
    fun datePickerIsRed() {
        openTool(Tools.ASTRONOMY)
        click(R.id.date_btn)
        isVisible(com.google.android.material.R.id.confirm_button)
        assertOnlyRed()
    }

    @Test
    fun timePickerIsRed() {
        openTool(Tools.TURN_BACK)
        click(R.id.edittext)
        isVisible(com.google.android.material.R.id.material_timepicker_ok_button)
        assertOnlyRed()
    }

    @Test
    fun dropdownsAndBottomSheetsAreRed() {
        openTool(Tools.CONVERT)
        click(R.id.to_units)
        hasText(string(R.string.coordinate_format_usng))
        assertOnlyRed()
        back()

        TestUtils.openQuickActions()
        clickQuickAction(Tools.QUICK_ACTION_CONVERT)
        isVisible(R.id.utm)
        assertOnlyRed()
    }

    private fun openTool(toolId: Long) {
        TestUtils.onMain { navController.navigate(Tools.getTool(context, toolId)!!.navAction) }
    }

    private fun assertOnlyRed() {
        waitFor {
            val pixels = getPixelsInsideEdges()
            assertTrue(pixels.any { Color.red(it) > 100 })
            assertTrue(pixels.all { Color.green(it) <= TOLERANCE && Color.blue(it) <= TOLERANCE })
        }
    }

    // Other apps and the system can draw at the edges of the screen
    private fun getPixelsInsideEdges(): IntArray {
        val screenshot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            .copy(Bitmap.Config.ARGB_8888, false)
        val top = screenshot.height / 10
        val left = screenshot.width / 20
        val height = screenshot.height - 2 * top
        val width = screenshot.width - 2 * left
        val pixels = IntArray(width * height)
        screenshot.getPixels(pixels, 0, width, left, top, width, height)
        screenshot.recycle()
        return pixels
    }

    companion object {
        // The edges of a dialog blend with the dimmed screen behind it
        private const val TOLERANCE = 16
    }
}

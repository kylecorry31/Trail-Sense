package com.kylecorry.trail_sense.shared.views

import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.ErrorBannerReason
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.click
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickOk
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isChecked
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isNotVisible
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.string
import com.kylecorry.trail_sense.test_utils.TestUtils
import com.kylecorry.trail_sense.test_utils.ToolTestBase
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import org.junit.Assume.assumeFalse
import org.junit.Test

class ErrorBannerViewTest : ToolTestBase(Tools.SETTINGS) {

    @Test
    fun cancelLeavesTheBannerEnabled() {
        assumeFalse(isStagingBuild)
        reportError()

        selectDoNotShowAgain()
        click(string(android.R.string.cancel), exact = true)
        isNotVisible(R.id.do_not_show_again)
        hasText(R.id.error_text, ERROR)

        click(R.id.error_close)
        isNotVisible(R.id.error_text)
        reportError()
        hasText(R.id.error_text, ERROR)
    }

    @Test
    fun okDisablesTheBannerWhenDoNotShowAgainIsChecked() {
        assumeFalse(isStagingBuild)
        reportError()

        selectDoNotShowAgain()
        clickOk()
        isNotVisible(R.id.error_text)

        reportError()
        isNotVisible(R.id.error_text)
    }

    private fun selectDoNotShowAgain() {
        click(R.id.error_text)
        click(string(R.string.do_not_show_again))
        isChecked(string(R.string.do_not_show_again))
    }

    private fun reportError() {
        scenario.onActivity {
            it.errorBanner.report(
                UserError(
                    ErrorBannerReason.NoCompass,
                    ERROR,
                    R.drawable.ic_compass_icon
                )
            )
        }
        TestUtils.waitForIdle()
    }

    private companion object {
        const val ERROR = "Test error"
    }
}

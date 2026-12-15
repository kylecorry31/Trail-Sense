package com.kylecorry.trail_sense.tools.whitenoise

import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.test_utils.AutomationLibrary
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.click
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickOk
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickQuickAction
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.input
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isChecked
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isFalse
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isNotChecked
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isNotVisible
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isTrue
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.not
import com.kylecorry.trail_sense.test_utils.TestUtils
import com.kylecorry.trail_sense.test_utils.TestUtils.waitFor
import com.kylecorry.trail_sense.test_utils.ToolTestBase
import com.kylecorry.trail_sense.test_utils.notifications.hasTitle
import com.kylecorry.trail_sense.test_utils.notifications.notification
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.WhiteNoiseService
import org.junit.Test


class ToolWhiteNoiseTest : ToolTestBase(Tools.WHITE_NOISE) {

    @Test
    fun canTurnWhiteNoiseOnAndOff() {
        click(R.id.white_noise_btn)

        if (AutomationLibrary.packageName == null) {
            waitFor {
                notification(WhiteNoiseService.NOTIFICATION_ID)
                    .hasTitle(R.string.tool_white_noise_title)
            }
        }

        isTrue {
            TestUtils.isPlayingMusic()
        }


        click(R.id.white_noise_btn)

        if (AutomationLibrary.packageName == null) {
            not { notification(WhiteNoiseService.NOTIFICATION_ID) }
        }
        isFalse {
            TestUtils.isPlayingMusic()
        }
    }

    @Test
    fun canChangeTheSleepSoundAndClearTheSleepTimerAfterPlaybackStops() {
        canChangeSleepSound()

        sleepTimerUiClearsAfterPlaybackStops()
    }

    @Test
    fun showsPinkNoiseWhenNoSoundIsSelected() {
        click("Pink noise")
        click("Pink noise")
        clickOk()
        hasText("Pink noise")
    }

    @Test
    fun keepsTheSleepTimerOnWhenItIsTurnedOnWhilePlaying() {
        click(R.id.white_noise_btn)
        isTrue { TestUtils.isPlayingMusic() }

        click(R.id.sleep_timer_switch)

        isFalse { TestUtils.isPlayingMusic() }
        isChecked(R.id.sleep_timer_switch)
    }

    @Test
    fun canTurnWhiteNoiseOnAndOffFromTheQuickAction() {
        verifyQuickAction()
    }

    @Test
    fun canSaveLoadAndDeleteAMix() {
        click("Custom")
        click("Summer night")
        clickOk()
        hasText("Crickets, Katydids, Low insects, High insects")

        click(R.id.mix_menu_btn)
        click("Save as new")
        input("Name", "My mix")
        clickOk()
        hasText("My mix")

        click("My mix")
        click("Thunderstorm")
        clickOk()
        hasText("Rain, Thunder, Wind")

        click("Thunderstorm")
        click("My mix")
        clickOk()
        hasText("Crickets, Katydids, Low insects, High insects")

        click(R.id.mix_menu_btn)
        click("Delete")
        clickOk()
        hasText("Custom")

        click("Custom")
        click("New mix")
        clickOk()
        hasText("Pink noise")
    }

    private fun canChangeSleepSound() {
        click("Pink noise")
        click("Crickets")
        clickOk()
        hasText("Crickets")
    }

    private fun canSetSleepTimer() {
        click(R.id.sleep_timer_switch)
        input(R.id.duration, "2")

        click(R.id.white_noise_btn)

        if (AutomationLibrary.packageName == null) {
            waitFor {
                notification(WhiteNoiseService.NOTIFICATION_ID)
                    .hasTitle(R.string.tool_white_noise_title)
            }
        }

        isTrue {
            TestUtils.isPlayingMusic()
        }


        if (AutomationLibrary.packageName == null) {
            not { notification(WhiteNoiseService.NOTIFICATION_ID) }
        }
        isFalse { TestUtils.isPlayingMusic() }
    }

    private fun sleepTimerUiClearsAfterPlaybackStops() {
        click(R.id.sleep_timer_switch)
        click(R.id.white_noise_btn)
        isTrue { TestUtils.isPlayingMusic() }

        click(R.id.white_noise_btn)
        isFalse { TestUtils.isPlayingMusic() }

        isNotChecked(R.id.sleep_timer_switch)
        isNotVisible(R.id.sleep_timer_picker)
    }

    private fun verifyQuickAction() {
        TestUtils.openQuickActions()
        clickQuickAction(Tools.QUICK_ACTION_WHITE_NOISE)

        if (AutomationLibrary.packageName == null) {
            waitFor {
                notification(WhiteNoiseService.NOTIFICATION_ID)
                    .hasTitle(R.string.tool_white_noise_title)
            }
        }

        isTrue {
            TestUtils.isPlayingMusic()
        }


        clickQuickAction(Tools.QUICK_ACTION_WHITE_NOISE)

        if (AutomationLibrary.packageName == null) {
            not { notification(WhiteNoiseService.NOTIFICATION_ID) }
        }

        isFalse { TestUtils.isPlayingMusic() }

        TestUtils.closeQuickActions()
    }
}

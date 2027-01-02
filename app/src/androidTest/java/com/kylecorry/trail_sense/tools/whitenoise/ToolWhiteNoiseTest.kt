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
        click("Play")

        if (AutomationLibrary.packageName == null) {
            waitFor {
                notification(WhiteNoiseService.NOTIFICATION_ID)
                    .hasTitle(R.string.tool_white_noise_title)
            }
        }

        isTrue {
            TestUtils.isPlayingMusic()
        }


        click("Stop")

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
        click(R.id.choose_sounds_btn)
        click("Pink noise")
        clickOk()
        hasText("Pink noise")
    }

    @Test
    fun keepsTheSleepTimerOnWhenItIsTurnedOnWhilePlaying() {
        click("Play")
        isTrue { TestUtils.isPlayingMusic() }

        turnOnSleepTimer("130")

        isFalse { TestUtils.isPlayingMusic() }
        isChecked(R.id.sleep_timer_switch)
        hasText(R.id.sleep_timer_duration, "1min 30s")
    }

    @Test
    fun keepsTheNewSleepTimerWhenItIsChangedWhileCountingDown() {
        turnOnSleepTimer("10000")
        click("Play")
        hasText(R.id.white_noise_status, "Playing, stops at")

        click(R.id.sleep_timer_edit_btn)
        enterDuration("5")

        isFalse { TestUtils.isPlayingMusic() }
        hasText(R.id.white_noise_status, "Off")
        isChecked(R.id.sleep_timer_switch)
    }

    @Test
    fun turnsTheSleepTimerBackOffWhenNoDurationIsChosen() {
        click(R.id.sleep_timer_switch)
        click("Cancel")
        isNotChecked(R.id.sleep_timer_switch)
        hasText(R.id.sleep_timer_duration, "Off")
    }

    @Test
    fun canTurnWhiteNoiseOnAndOffFromTheQuickAction() {
        verifyQuickAction()
    }

    @Test
    fun canSaveLoadAndDeleteAMix() {
        chooseMix("Summer night")
        hasSounds("Crickets", "Katydids", "Low insects", "High insects")

        click(R.id.mix_menu_btn)
        click("Save as new")
        input("Name", "My mix")
        clickOk()
        hasText(R.id.mix_name, "My mix")

        chooseMix("Thunderstorm")
        hasSounds("Rain", "Thunder", "Wind")

        chooseMix("My mix")
        hasSounds("Crickets", "Katydids", "Low insects", "High insects")

        click(R.id.mix_menu_btn)
        click("Delete")
        clickOk()
        hasText(R.id.mix_name, "Custom")

        chooseMix("New mix")
        hasSounds("Pink noise")
    }

    private fun chooseMix(name: String) {
        click(R.id.mix_name)
        click(name)
        clickOk()
    }

    private fun hasSounds(vararg names: String) {
        names.forEach { hasText(it) }
    }

    private fun turnOnSleepTimer(digits: String) {
        click(R.id.sleep_timer_switch)
        enterDuration(digits)
    }

    private fun enterDuration(digits: String) {
        click(R.id.duration)
        // WHY: The duration field reformats itself after each digit, so its text can't be set all at once
        TestUtils.device.executeShellCommand("input text $digits")
        clickOk()
    }

    private fun canChangeSleepSound() {
        click(R.id.choose_sounds_btn)
        click("Crickets")
        clickOk()
        hasSounds("Pink noise", "Crickets")
    }

    private fun sleepTimerUiClearsAfterPlaybackStops() {
        turnOnSleepTimer("10000")
        click("Play")
        isTrue { TestUtils.isPlayingMusic() }

        click("Stop")
        isFalse { TestUtils.isPlayingMusic() }

        isNotChecked(R.id.sleep_timer_switch)
        isNotVisible(R.id.sleep_timer_edit_btn)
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

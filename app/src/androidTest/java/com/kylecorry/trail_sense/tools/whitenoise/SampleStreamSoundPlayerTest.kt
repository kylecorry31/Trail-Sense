package com.kylecorry.trail_sense.tools.whitenoise

import android.media.AudioFormat
import androidx.test.platform.app.InstrumentationRegistry
import com.kylecorry.andromeda.sound.AudioUtils
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.SampleStreamSoundPlayer
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams.SampleStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class SampleStreamSoundPlayerTest {

    private val track = AudioUtils.createStream(44100, 44100, AudioFormat.CHANNEL_OUT_MONO)
    private val failed = CountDownLatch(1)
    private val player = SampleStreamSoundPlayer(Silence(), { failed.countDown() }, track)

    @Test
    fun reportsPlaybackWhichEndsOnItsOwn() {
        onMain { player.fadeOn() }

        onMain { track.stop() }

        assertTrue(failed.await(5, TimeUnit.SECONDS))
    }

    @Test
    fun doesNotReportPlaybackWhichIsTurnedOff() {
        onMain { player.fadeOn() }

        onMain { player.fadeOff(true) }

        assertFalse(failed.await(2, TimeUnit.SECONDS))
    }

    private fun onMain(action: () -> Unit) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(action)
    }

    private class Silence : SampleStream {
        override fun next(sampleRate: Int) = 0f
    }
}

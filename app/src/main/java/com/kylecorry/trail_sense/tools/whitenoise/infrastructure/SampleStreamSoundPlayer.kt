package com.kylecorry.trail_sense.tools.whitenoise.infrastructure

import android.media.AudioFormat
import android.media.AudioTrack
import com.kylecorry.andromeda.core.tryOrLog
import com.kylecorry.andromeda.sound.AudioUtils
import com.kylecorry.andromeda.sound.SoundPlayer
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams.SampleStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private const val SAMPLE_RATE = 44100

/* WHY: Android only routes tracks with at least 100 ms of buffer to the power saving (deep buffer)
 * output, and a large buffer also lets the CPU wake less often */
private const val BUFFER_FRAMES = SAMPLE_RATE

class SampleStreamSoundPlayer(
    private val stream: SampleStream,
    private val track: AudioTrack = createTrack(stream.channelCount)
) : SoundPlayer(track) {

    private val scope = CoroutineScope(Dispatchers.IO)

    override fun on() {
        if (isOn()) {
            return
        }
        super.on()
        write()
    }

    override fun fadeOn() {
        if (isOn()) {
            return
        }
        super.fadeOn()
        write()
    }

    private fun write() {
        scope.launch {
            tryOrLog {
                val buffer = ShortArray(track.bufferSizeInFrames * stream.channelCount)
                while (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    for (i in buffer.indices) {
                        val sample = stream.next(SAMPLE_RATE).coerceIn(-1f, 1f)
                        buffer[i] = (sample * Short.MAX_VALUE).toInt().toShort()
                    }
                    if (track.write(buffer, 0, buffer.size) < 0) {
                        break
                    }
                }
            }
        }
    }

    private companion object {
        fun createTrack(channelCount: Int): AudioTrack {
            val channel = if (channelCount == 2) {
                AudioFormat.CHANNEL_OUT_STEREO
            } else {
                AudioFormat.CHANNEL_OUT_MONO
            }
            // WHY: createStream sizes the buffer for one channel
            return AudioUtils.createStream(SAMPLE_RATE, BUFFER_FRAMES * channelCount, channel)
        }
    }
}

package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

/**
 * A short sound which can be heard again once it has finished, such as a drop of rain
 */
abstract class Voice {
    var isActive = false
        protected set
}

/**
 * A fixed number of voices which are reused, as creating them while playing could make the audio stutter
 */
class VoicePool<T : Voice>(@PublishedApi internal val voices: Array<T>) {

    inline fun forEachActive(action: (T) -> Unit) {
        for (voice in voices) {
            if (voice.isActive) {
                action(voice)
            }
        }
    }

    /**
     * Does nothing when every voice is busy
     */
    inline fun startIdle(start: (T) -> Unit) {
        for (voice in voices) {
            if (!voice.isActive) {
                start(voice)
                return
            }
        }
    }
}

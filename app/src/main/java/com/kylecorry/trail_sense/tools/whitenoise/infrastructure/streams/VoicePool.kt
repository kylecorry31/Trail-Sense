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
    @PublishedApi
    @JvmField
    internal var activeCount = 0

    inline fun forEachActive(action: (T) -> Unit) {
        var i = 0
        while (i < activeCount) {
            val voice = voices[i]
            if (voice.isActive) {
                action(voice)
            }
            if (voice.isActive) {
                i++
            } else {
                activeCount--
                voices[i] = voices[activeCount]
                voices[activeCount] = voice
            }
        }
    }

    /**
     * Does nothing when every voice is busy
     */
    inline fun startIdle(start: (T) -> Unit) {
        if (activeCount == voices.size) {
            return
        }
        val voice = voices[activeCount]
        start(voice)
        if (voice.isActive) {
            activeCount++
        }
    }
}

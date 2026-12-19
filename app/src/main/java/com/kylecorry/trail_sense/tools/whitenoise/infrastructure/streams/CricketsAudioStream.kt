package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.random.Random

class CricketsAudioStream(seed: Int = 0) : StereoSampleStream() {

    private val chirp = CricketChirp(Random(seed + 5))

    // WHY: The song echoes off the grass and leaves around the cricket, dying away in about 2/3 of a second
    private val lingering = ToneTail(
        Random(seed + 6),
        hertz = CricketChirp.FREE_HERTZ,
        fadeDecibelsPerSecond = 90f,
        feedPerSecond = 0.66f,
        flutterDecibels = 8.7f,
        flutterSeconds = 0.018f
    )
    private val hiss = ChirpHiss(chirp, seed + 7)
    private val neighbor = DistantCricket(seed + 8)

    override fun nextFrame(sampleRate: Int) {
        val tone = chirp.next(sampleRate)
        val near = tone + lingering.next(chirp.steadyLevel, sampleRate) + hiss.nextMono(sampleRate)
        setPanned(near * LEVEL, NEAR_PAN)
        addPanned(neighbor.next(sampleRate) * LEVEL, NEIGHBOR_PAN)
    }

    /**
     * A cricket of another kind further away, which trills in runs of strokes, heard through the leaves
     */
    private class DistantCricket(seed: Int) {
        private val song = CricketChirp(
            Random(seed),
            freeHertz = 4060f,
            trill = CricketChirp.Trill(mostStrokes = 12, restSeconds = 0.12f),
            hasOvertone = false
        )
        private val fading = Wander(WhiteNoiseSource(seed + 1), FADING_HERTZ)
        private val clock = ControlClock()
        private var gain = 0f

        fun next(sampleRate: Int): Float {
            clock.onStep(sampleRate) { seconds ->
                gain = DISTANCE_GAIN * decibelsToAmplitude(FADING_DECIBELS * fading.next(seconds))
            }
            return song.next(sampleRate) * gain
        }

        private companion object {
            // WHY: About 15 times as far away as the near cricket, so it is 15 times quieter
            const val DISTANCE_GAIN = 1f / 15f

            // WHY: Leaves moving between the cricket and the listener scatter the sound, so it swells and fades
            const val FADING_DECIBELS = 4f
            const val FADING_HERTZ = 2f
        }
    }

    private companion object {
        const val LEVEL = 0.225f
        val NEAR_PAN = Pan(0.4f)
        val NEIGHBOR_PAN = Pan(0.75f)
    }
}

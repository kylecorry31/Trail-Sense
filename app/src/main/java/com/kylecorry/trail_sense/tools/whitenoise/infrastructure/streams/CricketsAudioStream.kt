package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.random.Random

class CricketsAudioStream(seed: Int = 0) : StereoSampleStream() {

    private val chirp = CricketChirp(Random(seed + 5))
    private val lingering = ToneTail(
        Random(seed + 6),
        hertz = 4050f,
        fadeDecibelsPerSecond = 90f,
        feedPerSecond = 0.66f,
        flutterDecibels = 8.7f,
        flutterSeconds = 0.018f
    )
    private val hiss = ChirpHiss(chirp, seed + 7)
    private val neighbor = DistantCricket(Random(seed + 8))

    override fun nextFrame(sampleRate: Int) {
        val tone = chirp.next(sampleRate)
        val near = tone + lingering.next(chirp.steadyLevel, sampleRate) + hiss.nextMono(sampleRate)
        setPanned(near * LEVEL, NEAR_PAN)
        addPanned(neighbor.next(sampleRate) * LEVEL, NEIGHBOR_PAN)
    }

    /**
     * A far off cricket, heard as faint wavering pips in irregular runs
     */
    private class DistantCricket(private val random: Random) {
        private val pip = ToneBurst()
        private var seconds = 0f
        private var nextPipSeconds = 0f
        private var decibels = 0f

        fun next(sampleRate: Int): Float {
            if (seconds >= nextPipSeconds) {
                startPip()
            }
            seconds += 1f / sampleRate
            return pip.next(sampleRate)
        }

        private fun startPip() {
            seconds = 0f
            val length = random.nextBetween(0.02f, 0.045f)
            decibels = decibels * LEVEL_MEMORY + random.nextBetween(-LEVEL_STEP_DECIBELS, LEVEL_STEP_DECIBELS)
            pip.start(
                length,
                PIP_LEVEL * decibelsToAmplitude(decibels),
                hertz = random.nextBetween(3970f, 4150f),
                glide = random.nextBetween(-150f, 150f),
                arch = random.nextBetween(-220f, 220f)
            )
            val wait = if (random.nextFloat() < RUN_CHANCE) {
                random.nextBetween(0.028f, 0.075f)
            } else {
                random.nextBetween(0.09f, 0.2f)
            }
            nextPipSeconds = maxOf(wait, length)
        }

        private companion object {
            const val PIP_LEVEL = 0.027f
            const val LEVEL_MEMORY = 0.7f
            const val LEVEL_STEP_DECIBELS = 7f
            const val RUN_CHANCE = 0.85f
        }
    }

    private companion object {
        const val LEVEL = 0.225f
        val NEAR_PAN = Pan(0.4f)
        val NEIGHBOR_PAN = Pan(0.75f)
    }
}

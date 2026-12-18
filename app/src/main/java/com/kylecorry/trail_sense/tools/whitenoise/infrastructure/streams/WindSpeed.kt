package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.random.Random

/**
 * A gentle wind which swells, gusts, flutters, and now and then dies down into a lull
 */
class WindSpeed(private val random: Random, noise: WhiteNoiseSource) {

    /**
     * The speed, where 1 is the usual speed of this wind
     */
    var value = 1f
        private set

    private val swell = Wander(noise, SWELL_HERTZ)
    private val flutter = Wander(noise, FLUTTER_HERTZ)
    private val gusts = Array(GUST_SLOTS) { Gust() }
    private var nextGust = 0
    private val untilGust = Countdown(random.nextBetween(0f, GUST_EVERY_SECONDS))
    private val lull = Lull()
    private val untilLull = Countdown(random.nextBetween(0.2f, 0.8f) * LULL_EVERY_SECONDS)

    fun advance(seconds: Float) {
        if (untilGust.advance(seconds)) {
            if (!lull.isQuiet) {
                gusts[nextGust].start(random)
                nextGust = (nextGust + 1) % gusts.size
            }
            untilGust.restart(max(0.4f, random.nextExponential()) * GUST_EVERY_SECONDS)
        }
        if (untilLull.advance(seconds)) {
            lull.start(random)
            untilLull.restart(lull.seconds + max(0.3f, random.nextExponential()) * LULL_EVERY_SECONDS)
        }

        var gust = 0f
        for (it in gusts) {
            gust = max(gust, it.next(seconds))
        }
        val calm = lull.next(seconds)
        val flutterLeft = 1f - calm * (1f - LULL_FLUTTER)
        val speed = 1f +
                SWELL_DEPTH * swell.next(seconds) +
                gust * (1f - calm) +
                FLUTTER_DEPTH * flutter.next(seconds) * flutterLeft -
                lull.depth * calm
        value = max(speed, CALMEST)
    }

    private class Gust {
        private var age = Float.MAX_VALUE
        private var build = 1f
        private var fade = 1f
        private var size = 0f

        fun start(random: Random) {
            age = 0f
            build = random.nextBetween(0.8f, 2.5f)
            fade = random.nextBetween(1.5f, 3.5f)
            size = GUST_SIZE * exp(0.45f * random.nextNormal())
        }

        fun next(seconds: Float): Float {
            age += seconds
            return size * when {
                age < build -> 0.5f - 0.5f * cos(PI.toFloat() * age / build)
                else -> exp(-(age - build) / fade)
            }
        }
    }

    private class Lull {
        private var age = Float.MAX_VALUE
        private var ramp = 1f

        var seconds = 0f
            private set

        var depth = 0f
            private set

        /**
         * True during the lull and for a while after, while the wind should only pick up slowly
         */
        val isQuiet: Boolean
            get() = age < seconds + QUIET_AFTER_LULL_SECONDS

        fun start(random: Random) {
            age = 0f
            ramp = random.nextBetween(4f, 7f)
            seconds = 2 * ramp + random.nextBetween(6f, 14f)
            depth = random.nextBetween(0.2f, 0.3f)
        }

        /**
         * @return how far into the lull the wind is, from 0 (not at all) to 1 (fully)
         */
        fun next(seconds: Float): Float {
            age += seconds
            val progress = (minOf(age, this.seconds - age) / ramp).coerceIn(0f, 1f)
            return 0.5f - 0.5f * cos(PI.toFloat() * progress)
        }
    }

    companion object {
        private const val SWELL_HERTZ = 1 / 40f
        private const val SWELL_DEPTH = 0.05f
        private const val FLUTTER_HERTZ = 0.6f
        private const val FLUTTER_DEPTH = 0.06f
        private const val GUST_EVERY_SECONDS = 30f
        private const val GUST_SIZE = 0.32f
        private const val GUST_SLOTS = 3
        private const val LULL_EVERY_SECONDS = 60f
        private const val LULL_FLUTTER = 0.7f
        private const val QUIET_AFTER_LULL_SECONDS = 10f
        const val CALMEST = 0.55f

        private fun Random.nextExponential(): Float {
            return -ln(1f - nextFloat())
        }

        private fun Random.nextNormal(): Float {
            return (nextFloat() + nextFloat() + nextFloat()) * 2f - 3f
        }
    }
}

package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.random.nextFloat
import com.kylecorry.sol.math.statistics.PowerLawDistribution
import kotlin.math.PI
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Burning logs, where pockets of steam and sap in the wood heat up until their walls burst
 */
class CampfireAudioStream(seed: Int = 0) : StereoSampleStream() {

    private val random = Random(seed)
    private val heat = SmoothRandom(random, 4f, 12f)
    private val crackleNoise = WhiteNoiseSource(seed + 3)
    private val crackles = VoicePool(Array(MAX_CRACKLES) { Crackle() })
    private val leftFizz = Fizz(seed + 1)
    private val rightFizz = Fizz(seed + 2)
    private val flame = Flame(seed + 4)
    private val clock = ControlClock()

    private val nextAftershock = Countdown()
    private var aftershocksLeft = 0
    private var aftershockRadius = 0f

    override fun nextFrame(sampleRate: Int) {
        clock.onStep(sampleRate) { update(it, sampleRate) }

        silence()
        crackles.forEachActive { addPanned(it.next(crackleNoise.next(), sampleRate), it.pan) }
        val roar = flame.next(sampleRate)
        left = (left + leftFizz.next(sampleRate) + roar) * VOLUME
        right = (right + rightFizz.next(sampleRate) + roar) * VOLUME
    }

    private fun update(seconds: Float, sampleRate: Int) {
        val heat = heat.next(seconds, 0.6f, 1.4f)
        // WHY: Pockets burst as fast as the fire heats them, and most pockets are too small to hear alone
        val burstsPerSecond = BURSTS_PER_SECOND * heat
        leftFizz.burstsPerSecond = burstsPerSecond * FIZZ_SHARE / 2f
        rightFizz.burstsPerSecond = burstsPerSecond * FIZZ_SHARE / 2f
        flame.heat = heat

        nextAftershock.advance(seconds)
        if (random.nextEvent(burstsPerSecond * (1f - FIZZ_SHARE), seconds)) {
            burst(sampleRate, Pockets.AUDIBLE.sample(random))
        }
        // WHY: A crack which bursts a large pocket keeps running along the grain into the pockets beside it
        if (aftershocksLeft > 0 && nextAftershock.isDone) {
            aftershocksLeft--
            burst(sampleRate, aftershockRadius * random.nextFloat(0.3f, 0.7f))
            nextAftershock.restart(random.nextFloat(0.01f, 0.08f))
        }
    }

    private fun burst(sampleRate: Int, radius: Float) {
        crackles.startIdle { it.start(random, sampleRate, radius) }
        val size = radius / Pockets.LARGEST_RADIUS
        if (aftershocksLeft == 0 && random.nextFloat() < size) {
            aftershocksLeft = 1 + random.nextInt(3)
            aftershockRadius = radius
            nextAftershock.restart(0.02f)
        }
    }

    /**
     * Pockets in the wood, from tiny bubbles of steam to large pockets of sap, in millimeters
     */
    private object Pockets {
        const val SMALLEST_RADIUS = 0.04f
        const val AUDIBLE_RADIUS = 0.3f
        const val LARGEST_RADIUS = 2f

        /* WHY: A pocket wall of thickness t bursts at a pressure of about 2 x strength x t / r, so smaller
         * pockets hold a higher pressure, and the gas released does work of pressure times volume */
        fun energy(radius: Float): Float {
            return radius * radius / (LARGEST_RADIUS * LARGEST_RADIUS)
        }

        // WHY: Wood holds many more small pockets than large ones, in about the proportion of 1 / r^3
        private val ALL = PowerLawDistribution(SMALLEST_RADIUS, LARGEST_RADIUS, -3f)
        val INAUDIBLE = PowerLawDistribution(SMALLEST_RADIUS, AUDIBLE_RADIUS, -3f)
        val AUDIBLE = PowerLawDistribution(AUDIBLE_RADIUS, LARGEST_RADIUS, -3f)
        val INAUDIBLE_SHARE = ALL.cumulativeProbability(AUDIBLE_RADIUS)
    }

    /**
     * Pockets too small to be heard alone, which together make the fire hiss
     */
    private class Fizz(seed: Int) {
        var burstsPerSecond = 0f
        private val random = Random(seed + 7)
        private val noise = WhiteNoiseSource(seed + 7)
        private val filter = BandPass(700f, 10000f)
        private val tick = DecayEnvelope()
        private val bursts = RandomEvents(random)

        fun next(sampleRate: Int): Float {
            if (bursts.isDue(burstsPerSecond, sampleRate)) {
                val radius = Pockets.INAUDIBLE.sample(random)
                val ringSeconds = Crackle.ringSeconds(radius)
                // WHY: A small burst releases its energy as the same short snap as a large one, spread over its ring
                val level = Crackle.snapLevel(radius) * sqrt(Crackle.SNAP_SECONDS / ringSeconds)
                tick.start(level, ringSeconds, sampleRate)
            }
            return filter.next(noise.next() * tick.next(), sampleRate)
        }
    }

    /**
     * The low roar of the flames, which puff at a rate set by the size of the fire
     */
    private class Flame(seed: Int) {
        var heat = 1f
        private val noise = WhiteNoiseSource(seed)
        private val tone = LowPass(FLAME_HERTZ, poles = 2)
        private val puff = SineOscillator(PUFFS_PER_SECOND)

        fun next(sampleRate: Int): Float {
            val swell = 1f + PUFF_DEPTH * puff.next(sampleRate)
            return tone.next(noise.next(), sampleRate) * FLAME_LEVEL * heat * swell
        }
    }

    private class Crackle : Voice() {
        val pan = Pan(0.5f)
        private val filter = BandPass()
        private val snap = DecayEnvelope()
        private val tail = DecayEnvelope()
        private var framesLeft = 0

        fun start(random: Random, sampleRate: Int, radius: Float) {
            isActive = true
            val ringSeconds = ringSeconds(radius)
            /* WHY: A real pop is one very short spike followed by a faint tail. A longer burst sounds like
             * a key being pressed */
            val level = snapLevel(radius)
            snap.start(level, SNAP_SECONDS, sampleRate)
            tail.start(level * TAIL / SNAP, ringSeconds * 1.3f, sampleRate)
            val lowHertz = lowestHertz(radius) * random.nextFloat(0.8f, 1.25f)
            val crackMeters = 2f * radius / 1000f
            val highHertz = CRACK_SPEED / (2f * PI.toFloat() * crackMeters)
            filter.tune(lowHertz, minOf(highHertz, 0.45f * sampleRate))
            framesLeft = (sampleRate * ringSeconds * 9f).toInt()
            pan.moveTo(random.nextFloat(0.3f, 0.7f))
        }

        fun next(white: Float, sampleRate: Int): Float {
            // WHY: A real crack's tail is ragged, made of many tiny fractures rather than a smooth fade
            val ragged = white * white * white * 3f
            val excitation = white * snap.next() + ragged * tail.next()
            framesLeft--
            if (framesLeft <= 0) {
                isActive = false
            }
            return filter.next(excitation, sampleRate)
        }

        companion object {
            private const val SNAP = 4.5f
            const val SNAP_SECONDS = 0.00012f
            private const val TAIL = 0.34f

            // WHY: A longer split lets the wood around it flex and sound lower, like a larger plate
            fun lowestHertz(radius: Float): Float {
                return 600f / radius
            }

            fun snapLevel(radius: Float): Float {
                return BURST_LEVEL * SNAP * sqrt(Pockets.energy(radius))
            }

            fun ringSeconds(radius: Float): Float {
                return 0.001f + 0.0012f * radius
            }
        }
    }

    companion object {
        private const val MAX_CRACKLES = 10
        private const val BURSTS_PER_SECOND = 300f
        private val FIZZ_SHARE = Pockets.INAUDIBLE_SHARE
        private const val BURST_LEVEL = 0.19f

        // WHY: Cracks run through wood at a few hundred meters per second, so a shorter crack is a sharper click
        private const val CRACK_SPEED = 400f

        /* WHY: A fire of diameter D meters puffs about 1.5 / sqrt(D) times a second, here a campfire about half
         * a meter across */
        private const val PUFFS_PER_SECOND = 2.1f
        private const val PUFF_DEPTH = 0.35f
        private const val FLAME_HERTZ = 180f
        private const val FLAME_LEVEL = 0.0025f
        private const val VOLUME = 0.9f
    }
}

package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.random.nextFloat
import com.kylecorry.sol.science.acoustics.Acoustics
import com.kylecorry.sol.science.physics.Physics
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * A babbling stream, where water falling over stones traps bubbles of air which ring as they rise
 * (van den Doel 2005, Physically based models for liquid sounds)
 */
class StreamAudioStream(seed: Int = 0) : SampleStream {
    private val random = Random(seed)
    private val stretches = Array(STRETCHES) { Wander(WhiteNoiseSource(seed + 10 + it), FLOW_HERTZ) }
    private val clock = ControlClock()
    private val bubbles = VoicePool(Array(MAX_BUBBLES) { Bubble() })
    private val splashes = VoicePool(Array(MAX_SPLASHES) { Splash(random) })
    private val farWater = FarWater(seed + 2)
    private val splashTimes = RandomEvents(random)
    private var splashesPerSecond = SPLASHES_PER_SECOND

    override fun next(sampleRate: Int): Float {
        clock.onStep(sampleRate, ::updateFlow)
        if (splashTimes.isDue(splashesPerSecond, sampleRate)) {
            splashes.startIdle { it.start() }
        }
        splashes.forEachActive { splash ->
            if (splash.isBubbleDue(sampleRate)) {
                val radius = BUBBLE_SIZES.nextRadius(random)
                bubbles.startIdle { it.start(radius, splash.level, sampleRate) }
            }
        }

        var sum = farWater.next(sampleRate)
        bubbles.forEachActive { sum += it.next() }
        return sum * VOLUME
    }

    private fun updateFlow(seconds: Float) {
        // WHY: The kinetic energy carried over a stone per second grows with the cube of flow speed
        var rate = 0f
        for (stretch in stretches) {
            val speed = 1f + FLOW_SPREAD * stretch.next(seconds)
            rate += speed * speed * speed
        }
        splashesPerSecond = SPLASHES_PER_SECOND * rate / STRETCHES
    }

    /**
     * Water falling onto the surface in one place, which traps a few bubbles one after another
     */
    private class Splash(private val random: Random) : Voice() {
        var level = 0f
            private set
        private var bubblesLeft = 0
        private val bubbleTimes = RandomEvents(random)

        fun start() {
            isActive = true
            bubblesLeft = 1 + random.nextInt(2 * BUBBLES_PER_SPLASH)
            bubbleTimes.restart()
            var meters: Float
            do {
                val along = random.nextFloat(-NEAR_METERS, NEAR_METERS)
                val across = random.nextFloat(NEAREST_METERS, NEAREST_METERS + STREAM_WIDTH_METERS)
                meters = sqrt(along * along + across * across)
            } while (meters > NEAR_METERS)
            level = Acoustics.getSphericalSpreading(meters, NEAREST_METERS)
        }

        fun isBubbleDue(sampleRate: Int): Boolean {
            if (!bubbleTimes.isDue(1f / SPLASH_SECONDS, sampleRate)) {
                return false
            }
            bubblesLeft--
            isActive = bubblesLeft > 0
            return true
        }
    }

    /**
     * The bubbles too many to hear one at a time, which blur into noise whose power is the sum of the ring of every
     * bubble
     */
    private class FarWater(seed: Int) {
        private val noise = WhiteNoiseSource(seed)
        private var tunedSampleRate = 0
        private var lowStep = 0f
        private var highStep = 0f
        private var smallestStep = 0f
        private var low1 = 0f
        private var low2 = 0f
        private var high1 = 0f
        private var high2 = 0f
        private var smallest = 0f
        private var gain = 0f

        // WHY: The filters are written out, as calling a filter object per stage on every sample costs too much
        fun next(sampleRate: Int): Float {
            if (sampleRate != tunedSampleRate) {
                tune(sampleRate)
            }
            val white = noise.next()
            low1 += lowStep * (white - low1)
            val aboveOnce = white - low1
            low2 += lowStep * (aboveOnce - low2)
            val aboveLargest = aboveOnce - low2
            high1 += highStep * (aboveLargest - high1)
            high2 += highStep * (high1 - high2)
            smallest += smallestStep * (high2 - smallest)
            return smallest * gain
        }

        private fun tune(sampleRate: Int) {
            lowStep = onePoleStep(LARGEST_RING_HERTZ, sampleRate)
            highStep = onePoleStep(SMALL_RING_HERTZ, sampleRate)
            smallestStep = onePoleStep(SMALLEST_RING_HERTZ, sampleRate)
            gain = sqrt(power() / filteredNoisePower(sampleRate))
            tunedSampleRate = sampleRate
        }

        // WHY: A ring which fades at a rate d holds 1 / 4d of its starting power
        private fun power(): Float {
            val bubblesPerSquareMeter = SPLASHES_PER_SECOND * AVERAGE_BUBBLES_PER_SPLASH / StreamStrip.nearArea()
            val bubblesPerSecond = bubblesPerSquareMeter * NEAREST_METERS * NEAREST_METERS * StreamStrip.farLoudness()
            val radiusStep = (LARGEST_RADIUS_MILLIMETERS / SMALLEST_RADIUS_MILLIMETERS).pow(1f / SIZE_STEPS)
            var radius = SMALLEST_RADIUS_MILLIMETERS
            var power = 0f
            repeat(SIZE_STEPS) {
                val share = BUBBLE_SIZES.density(radius) * radius * (radiusStep - 1f)
                power += bubblesPerSecond * share / (4f * Acoustics.getBubbleDamping(radius))
                radius *= radiusStep
            }
            return power
        }

        private fun filteredNoisePower(sampleRate: Int): Float {
            val nyquist = sampleRate / 2f
            var power = 0f
            repeat(SIZE_STEPS) {
                val hertz = nyquist * (it + 0.5f) / SIZE_STEPS
                val low = 1f / (1f + (hertz / LARGEST_RING_HERTZ).pow(2))
                val high = 1f / (1f + (hertz / SMALL_RING_HERTZ).pow(2))
                val smallest = 1f / (1f + (hertz / SMALLEST_RING_HERTZ).pow(2))
                power += (1f - low) * (1f - low) * high * high * smallest / SIZE_STEPS
            }
            return power * WHITE_NOISE_POWER
        }

        private companion object {
            const val SIZE_STEPS = 200
            const val WHITE_NOISE_POWER = 1f / 3f

            /* WHY: The rings of all the bubbles add up to a spectrum which is flat from the pitch of the largest
             * bubble up to the pitch of the bubbles the turbulence breaks apart, and falls away by about 8 dB per
             * octave above it, as two poles a little above that pitch follow */
            val LARGEST_RING_HERTZ = Acoustics.getBubbleResonantFrequency(LARGEST_RADIUS_MILLIMETERS)
            val SMALL_RING_HERTZ = 2.5f * Acoustics.getBubbleResonantFrequency(BREAKUP_RADIUS_MILLIMETERS)
            val SMALLEST_RING_HERTZ = Acoustics.getBubbleResonantFrequency(SMALLEST_RADIUS_MILLIMETERS)
        }
    }

    /**
     * The water surface, a strip running past the listener on the bank, split into the part near enough to hear
     * each bubble and the rest
     */
    private object StreamStrip {
        private const val STEPS = 200

        fun nearArea(): Float {
            return integrateAcross { across -> 2f * nearHalfLength(across) }
        }

        /**
         * @return the sum of 1 / r^2 over the far part of the strip, in bubbles per square meter heard as if at 1 m
         */
        fun farLoudness(): Float {
            return integrateAcross { across ->
                2f * Acoustics.getLineSourceLoudness(nearHalfLength(across), Float.POSITIVE_INFINITY, across)
            }
        }

        private fun nearHalfLength(across: Float): Float {
            return sqrt(max(0f, NEAR_METERS * NEAR_METERS - across * across))
        }

        private inline fun integrateAcross(value: (Float) -> Float): Float {
            val step = STREAM_WIDTH_METERS / STEPS
            var sum = 0f
            repeat(STEPS) {
                sum += value(NEAREST_METERS + (it + 0.5f) * step) * step
            }
            return sum
        }
    }

    /**
     * One bubble ringing at its Minnaert frequency as it rises
     */
    private class Bubble : Voice() {
        private var phase = 0f
        private var cyclesPerSample = 0f
        private var risePerSample = 0f
        private var level = 0f
        private var kept = 0f
        private var silent = 0f
        private var unformed = 0f
        private var forming = 0f

        fun start(radiusMillimeters: Float, distanceLevel: Float, sampleRate: Int) {
            isActive = true
            val damping = Acoustics.getBubbleDamping(radiusMillimeters)
            phase = 0f
            cyclesPerSample = Acoustics.getBubbleResonantFrequency(radiusMillimeters) / sampleRate
            // WHY: The pitch rises as the bubble nears the surface, which is what makes it sound like water
            risePerSample = 1f + PITCH_RISE * damping / sampleRate
            kept = exp(-damping / sampleRate)
            /* WHY: A bubble radiates a pressure of rho w^2 r^2 e / distance, and as w is about 1 / r, every bubble
             * started with the same share e of its radius in motion is as loud as any other */
            level = distanceLevel
            silent = level * SILENT
            // WHY: The bubble starts ringing as its neck pinches off, which takes about one cycle
            unformed = 1f
            forming = exp(-cyclesPerSample)
        }

        fun next(): Float {
            val sample = SineTable.sine(phase) * level * (1f - unformed)
            unformed *= forming
            phase += cyclesPerSample
            if (phase >= 1f) phase -= 1f
            cyclesPerSample *= risePerSample
            level *= kept
            if (level < silent) {
                isActive = false
            }
            return sample
        }
    }

    private companion object {
        const val VOLUME = 0.1379f
        const val MAX_BUBBLES = 48
        const val MAX_SPLASHES = 16
        const val SPLASHES_PER_SECOND = 143f
        const val BUBBLES_PER_SPLASH = 4
        const val SPLASH_SECONDS = 0.004f
        const val FLOW_SPREAD = 0.12f
        const val FLOW_HERTZ = 0.5f
        const val STRETCHES = 6
        // WHY: Someone sitting on the bank has their ears about 1.2 m from the nearest water
        const val NEAREST_METERS = 1.2f
        const val NEAR_METERS = 3f
        const val STREAM_WIDTH_METERS = 2f
        const val SMALLEST_RADIUS_MILLIMETERS = 0.25f
        // WHY: A riffle about 1 m/s fast on a 2% slope loses about g * slope * speed = 0.2 W/kg to turbulence
        const val TURBULENCE_WATTS_PER_KILOGRAM = 0.2f
        val BREAKUP_RADIUS_MILLIMETERS = Physics.getHinzeBubbleRadius(TURBULENCE_WATTS_PER_KILOGRAM)
        // WHY: Water tumbling over stones falls only a few centimeters, in sheets too thin to wrap around wider pockets of air
        const val LARGEST_RADIUS_MILLIMETERS = 6.5f
        const val PITCH_RISE = 0.1f
        const val SILENT = 0.03f
        const val AVERAGE_BUBBLES_PER_SPLASH = BUBBLES_PER_SPLASH + 0.5f
        val BUBBLE_SIZES = BubbleSizes(
            SMALLEST_RADIUS_MILLIMETERS,
            BREAKUP_RADIUS_MILLIMETERS,
            LARGEST_RADIUS_MILLIMETERS
        )
    }
}

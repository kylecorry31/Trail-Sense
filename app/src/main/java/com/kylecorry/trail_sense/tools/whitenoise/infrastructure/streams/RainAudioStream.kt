package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.random.nextExponential
import com.kylecorry.sol.math.random.nextRadiusInRing
import com.kylecorry.sol.science.acoustics.Acoustics
import com.kylecorry.sol.science.meteorology.Meteorology
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Steady rain landing all around, from the drops close by which are heard one at a time to the countless
 * drops further away which blur into a hiss
 */
class RainAudioStream(seed: Int = 0) : SampleStream {
    private val random = Random(seed)
    private val nearNoise = WhiteNoiseSource(seed + 1)
    private val farNoise = WhiteNoiseSource(seed + 2)
    private val rainfall = Wander(WhiteNoiseSource(seed + 3), RAINFALL_HERTZ)
    private val clock = ControlClock()
    private val dropSizes = DropSizes()
    private val nearImpacts = typicalImpacts()
    private val farImpacts = typicalImpacts()
    private val farAir = LowPass(FAR_AIR_HERTZ)
    private val drops = VoicePool(Array(MAX_DROPS) { Drop() })
    private val dropTimes = RandomEvents(random)
    private var nearLevel = 0f
    private var farLevel = 0f
    private var dropsPerSecond = 0f

    override fun next(sampleRate: Int): Float {
        clock.onStep(sampleRate) { seconds -> updateRainfall(seconds, sampleRate) }
        if (dropTimes.isDue(dropsPerSecond, sampleRate) && dropsPerSecond > 0f) {
            startDrop(sampleRate)
        }

        val near = nearImpacts.next(nearNoise.next() * nearLevel, sampleRate)
        val far = farAir.next(farImpacts.next(farNoise.next() * farLevel, sampleRate), sampleRate)
        var sum = near + far
        drops.forEachActive { sum += it.next(sampleRate) }
        return sum * VOLUME
    }

    private fun updateRainfall(seconds: Float, sampleRate: Int) {
        val millimetersPerHour = RAINFALL_MILLIMETERS_PER_HOUR * exp(RAINFALL_SPREAD * rainfall.next(seconds))
        dropSizes.update(millimetersPerHour)
        // WHY: Uniform noise has a third of the power of its peak, and each sample stands in for many impacts
        val impactPower = 3f * dropSizes.impactPower / sampleRate
        nearLevel = sqrt(impactPower * NEAR_LOUDNESS)
        farLevel = sqrt(impactPower * FAR_LOUDNESS)
        dropsPerSecond = dropSizes.largeDropsPerSquareMeter * TICK_AREA
    }

    private fun startDrop(sampleRate: Int) {
        val diameter = (LARGE_DROP_MILLIMETERS + random.nextExponential(1f / dropSizes.falloff))
            .coerceAtMost(LARGEST_DROP_MILLIMETERS)
        val meters = random.nextRadiusInRing(NEAREST_METERS, TICK_METERS)
        drops.startIdle { it.start(diameter, meters, sampleRate) }
    }

    /**
     * One drop landing close enough to be heard alone
     */
    private class Drop : Voice() {
        private val impact = BandPass()
        private var strike = 0f
        private var framesLeft = 0

        fun start(diameter: Float, meters: Float, sampleRate: Int) {
            isActive = true
            impact.tune(Raindrops.impactHertz(diameter), Raindrops.peakForceHertz(diameter))
            strike = Acoustics.getSphericalSpreading(meters, 1f) * sqrt(Raindrops.impactEnergy(diameter))
            framesLeft = (sampleRate * 8f * Raindrops.contactSeconds(diameter)).toInt() + 1
        }

        fun next(sampleRate: Int): Float {
            val output = impact.next(strike, sampleRate)
            strike = 0f
            framesLeft--
            if (framesLeft <= 0) {
                isActive = false
            }
            return output
        }
    }

    /**
     * The drops falling on each square meter each second, from a Marshall-Palmer spread of sizes
     */
    private class DropSizes {
        var falloff = 0f
            private set
        var impactPower = 0f
            private set
        var largeDropsPerSquareMeter = 0f
            private set

        fun update(millimetersPerHour: Float) {
            falloff = Meteorology.getRaindropSizeFalloff(millimetersPerHour)
            var power = 0f
            var largeDrops = 0f
            for (bin in DIAMETERS.indices) {
                val density = Meteorology.RAINDROP_SIZE_INTERCEPT * exp(-falloff * DIAMETERS[bin])
                val flux = density * SPEEDS[bin]
                power += flux * ENERGIES[bin]
                if (DIAMETERS[bin] >= LARGE_DROP_MILLIMETERS) {
                    largeDrops += flux
                }
            }
            impactPower = power * BIN_MILLIMETERS
            largeDropsPerSquareMeter = largeDrops * BIN_MILLIMETERS
        }

        private companion object {
            const val BINS = 24
            const val SMALLEST_MILLIMETERS = 0.3f
            const val BIN_MILLIMETERS = (LARGEST_DROP_MILLIMETERS - SMALLEST_MILLIMETERS) / BINS
            val DIAMETERS = FloatArray(BINS) {
                SMALLEST_MILLIMETERS + (LARGEST_DROP_MILLIMETERS - SMALLEST_MILLIMETERS) * (it + 0.5f) / BINS
            }
            val SPEEDS = FloatArray(BINS) { Meteorology.getRaindropTerminalVelocity(DIAMETERS[it]) }
            val ENERGIES = FloatArray(BINS) { Raindrops.impactEnergy(DIAMETERS[it]) }
        }
    }

    companion object {
        private const val VOLUME = 0.0566f
        private const val MAX_DROPS = 8
        private const val RAINFALL_MILLIMETERS_PER_HOUR = 4f
        private const val RAINFALL_SPREAD = 0.3f
        private const val RAINFALL_HERTZ = 0.03f
        private const val TYPICAL_DIAMETER_MILLIMETERS = 2.5f
        private const val LARGE_DROP_MILLIMETERS = 3f
        private const val LARGEST_DROP_MILLIMETERS = 6f
        private const val NEAREST_METERS = 0.5f
        private const val TICK_METERS = 1.5f
        private const val NEAR_SHELL_METERS = 8f
        private const val FARTHEST_METERS = 128f

        private val TICK_AREA = PI.toFloat() * (TICK_METERS * TICK_METERS - NEAREST_METERS * NEAREST_METERS)
        private val NEAR_LOUDNESS = Acoustics.getRingSourceLoudness(NEAREST_METERS, NEAR_SHELL_METERS)
        private val FAR_LOUDNESS = Acoustics.getRingSourceLoudness(NEAR_SHELL_METERS, FARTHEST_METERS)

        // WHY: Drops further than 8 m are heard through about 30 m of air on average, which softens their highest frequencies
        private val FAR_AIR_HERTZ = Acoustics.getHalfPowerFrequency(meters = 30f, celsius = 15f, humidityPercent = 90f)

        private fun typicalImpacts(): BandPass {
            return BandPass(
                Raindrops.impactHertz(TYPICAL_DIAMETER_MILLIMETERS),
                Raindrops.peakForceHertz(TYPICAL_DIAMETER_MILLIMETERS)
            )
        }
    }
}

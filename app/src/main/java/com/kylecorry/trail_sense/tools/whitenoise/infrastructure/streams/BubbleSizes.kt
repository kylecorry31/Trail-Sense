package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.statistics.PowerLawDistribution
import kotlin.random.Random

/**
 * The sizes of bubbles trapped by breaking water, as measured by Deane and Stokes (2002): their number falls as
 * r^-3/2 up to the size where turbulence starts to break bubbles apart, and as r^-10/3 above it
 */
class BubbleSizes(smallestMillimeters: Float, private val breakupMillimeters: Float, largestMillimeters: Float) {
    private val small = PowerLawDistribution(smallestMillimeters, breakupMillimeters, -1.5f)
    private val large = PowerLawDistribution(breakupMillimeters, largestMillimeters, -10f / 3f)

    // WHY: The two parts meet without a step at the breakup size
    private val smallChance = large.probability(breakupMillimeters) /
            (small.probability(breakupMillimeters) + large.probability(breakupMillimeters))

    /**
     * @return the share of bubbles per millimeter of radius
     */
    fun density(radiusMillimeters: Float): Float {
        return if (radiusMillimeters < breakupMillimeters) {
            smallChance * small.probability(radiusMillimeters)
        } else {
            (1f - smallChance) * large.probability(radiusMillimeters)
        }
    }

    fun nextRadius(random: Random): Float {
        return if (random.nextFloat() < smallChance) small.sample(random) else large.sample(random)
    }
}

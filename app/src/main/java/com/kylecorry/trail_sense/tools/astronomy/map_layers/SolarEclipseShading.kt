package com.kylecorry.trail_sense.tools.astronomy.map_layers

import kotlin.math.roundToInt

internal object SolarEclipseShading {

    private const val MAX_ALPHA = 200
    private const val MIN_CHANGE = 1e-12

    private val bandObscurations = doubleArrayOf(0.05, 0.1, 0.2, 0.3, 0.4, 0.5, 0.6, 0.7, 0.8, 0.9, 0.98)
    private val bandDarkness = doubleArrayOf(0.1, 0.2, 0.3, 0.4, 0.5, 0.6, 0.7, 0.8, 0.9, 0.95, 1.0)

    /**
     * @param obscuration the fraction of the sun which is covered
     * @param changePerPixel how much the obscuration changes over a pixel. Band edges are blended over one pixel.
     */
    fun getBandedAlpha(obscuration: Double, changePerPixel: Double): Int {
        var darkness = 0.0
        var previous = 0.0
        for (i in bandObscurations.indices) {
            val pixelsPastEdge = (obscuration - bandObscurations[i]) / changePerPixel.coerceAtLeast(MIN_CHANGE)
            if (pixelsPastEdge <= -0.5) {
                break
            }
            darkness += (bandDarkness[i] - previous) * (pixelsPastEdge + 0.5).coerceAtMost(1.0)
            previous = bandDarkness[i]
        }
        return (MAX_ALPHA * darkness).roundToInt()
    }

    fun getSmoothAlpha(obscuration: Double): Int {
        return (MAX_ALPHA * obscuration).roundToInt()
    }
}

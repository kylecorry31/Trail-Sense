package com.kylecorry.trail_sense.tools.astronomy.map_layers

import com.kylecorry.sol.math.MathExtensions.toDegrees
import com.kylecorry.sol.math.interpolation.Interpolation
import com.kylecorry.sol.math.trigonometry.Trigonometry.cosDegrees
import com.kylecorry.sol.math.trigonometry.Trigonometry.sinDegrees
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyService
import kotlin.math.asin
import kotlin.math.roundToInt

internal object NightShading {

    private const val MAX_ALPHA = 200
    private const val SMOOTH_STEPS = 1024

    private val bandAltitudes = doubleArrayOf(
        AstronomyService.SUN_MIN_ALTITUDE_ACTUAL.toDouble(),
        AstronomyService.SUN_MIN_ALTITUDE_CIVIL.toDouble(),
        AstronomyService.SUN_MIN_ALTITUDE_NAUTICAL.toDouble(),
        AstronomyService.SUN_MIN_ALTITUDE_ASTRONOMICAL.toDouble()
    )
    private val bandSines = DoubleArray(bandAltitudes.size) { sinDegrees(bandAltitudes[it]) }
    private val bandCosines = DoubleArray(bandAltitudes.size) { cosDegrees(bandAltitudes[it]) }
    private val darkestSine = bandSines.last()
    private val smoothAlphas = IntArray(SMOOTH_STEPS) {
        val altitude = asin(darkestSine * it / (SMOOTH_STEPS - 1)).toDegrees()
        (MAX_ALPHA * Interpolation.norm(altitude, 0.0, bandAltitudes.last())).roundToInt()
    }

    /**
     * @param sinAltitude the sine of the sun's altitude
     * @param pixelAngle the angle a pixel covers on the ground, in radians. Band edges are blended over one pixel.
     */
    fun getBandedAlpha(sinAltitude: Double, pixelAngle: Double): Int {
        var bands = 0.0
        for (i in bandSines.indices) {
            val pixelsPastEdge = (bandSines[i] - sinAltitude) / (pixelAngle * bandCosines[i])
            if (pixelsPastEdge <= -0.5) {
                break
            }
            bands += (pixelsPastEdge + 0.5).coerceIn(0.0, 1.0)
        }
        return (MAX_ALPHA * bands / bandSines.size).roundToInt()
    }

    /**
     * @param sinAltitude the sine of the sun's altitude
     */
    fun getSmoothAlpha(sinAltitude: Double): Int {
        val index = (sinAltitude / darkestSine * smoothAlphas.lastIndex).roundToInt()
        return smoothAlphas[index.coerceIn(0, smoothAlphas.lastIndex)]
    }
}

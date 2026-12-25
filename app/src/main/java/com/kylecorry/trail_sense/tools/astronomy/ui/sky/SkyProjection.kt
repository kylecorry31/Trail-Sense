package com.kylecorry.trail_sense.tools.astronomy.ui.sky

import com.kylecorry.sol.math.trigonometry.Trigonometry
import com.kylecorry.sol.science.astronomy.units.CelestialObservation
import kotlin.math.abs

/**
 * @param azimuth the azimuth at the center, using the same north reference as the positions being drawn
 * @param top the pixel of the highest altitude
 * @param highestAltitude the highest altitude that the sun and moon can reach
 * @param horizon the pixel of the horizon
 * @param horizonPixelsPerDegree the vertical scale at and below the horizon
 */
class SkyProjection(
    private val azimuth: Float,
    private val width: Float,
    private val top: Float,
    private val highestAltitude: Float,
    val horizon: Float,
    private val horizonPixelsPerDegree: Float
) {

    val pixelsPerDegree = width / WIDTH_DEGREES

    fun getX(position: CelestialObservation): Float {
        return width / 2 + getOffset(position.azimuth.value) * pixelsPerDegree
    }

    // WHY: The scale changes gradually above the horizon, so paths don't bend where they cross it
    fun getY(position: CelestialObservation): Float {
        val height = position.altitude * horizonPixelsPerDegree
        if (position.altitude <= 0) {
            return horizon - height
        }
        val stretch = highestAltitude * horizonPixelsPerDegree / (horizon - top)
        val scale = 1 + (stretch - 1) * position.altitude / highestAltitude
        return horizon - height / scale.coerceAtLeast(MIN_SCALE)
    }

    fun isInFront(position: CelestialObservation): Boolean {
        return abs(getOffset(position.azimuth.value)) < MAX_OFFSET
    }

    private fun getOffset(azimuth: Float): Float {
        return Trigonometry.deltaAngle(this.azimuth, azimuth)
    }

    companion object {
        private const val WIDTH_DEGREES = 280f
        private const val MIN_SCALE = 0.2f
        private const val MAX_OFFSET = 150f
    }
}

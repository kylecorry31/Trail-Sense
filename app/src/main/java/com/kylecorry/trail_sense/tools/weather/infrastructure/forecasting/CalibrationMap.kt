package com.kylecorry.trail_sense.tools.weather.infrastructure.forecasting

import com.kylecorry.sol.math.interpolation.Interpolation

/**
 * @param chances the knots, ascending
 * @param rates the calibrated chance at each knot
 */
internal class CalibrationMap(private val chances: FloatArray, private val rates: FloatArray) {

    fun calibrate(chance: Float): Float {
        if (chance <= chances.first()) {
            return rates.first()
        }
        if (chance >= chances.last()) {
            return rates.last()
        }
        val upper = chances.indexOfFirst { it > chance }
        val lower = upper - 1
        return Interpolation.map(chance, chances[lower], chances[upper], rates[lower], rates[upper])
    }
}

package com.kylecorry.trail_sense.tools.weather.ui.charts

import com.kylecorry.sol.math.MathExtensions.roundNearest
import com.kylecorry.sol.math.Range
import kotlin.math.ceil

object RoundedChartRange {

    /**
     * @param margin the least space between the values and either end
     * @param rounding the start, middle and end are multiples of this
     */
    fun of(values: List<Float>, margin: Float, minimumRange: Float, rounding: Float): Range<Float> {
        val lowest = values.minOrNull() ?: 0f
        val highest = values.maxOrNull() ?: 0f
        val middle = ((lowest + highest) / 2).roundNearest(rounding)
        val distanceToEnd = maxOf(minimumRange / 2, highest + margin - middle, middle - lowest + margin)
        val roundedDistance = ceil(distanceToEnd / rounding) * rounding
        return Range(middle - roundedDistance, middle + roundedDistance)
    }
}

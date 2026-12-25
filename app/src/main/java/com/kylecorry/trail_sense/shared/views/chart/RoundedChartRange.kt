package com.kylecorry.trail_sense.shared.views.chart

import com.kylecorry.sol.math.MathExtensions.roundNearest
import com.kylecorry.sol.math.Range
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

object RoundedChartRange {

    private const val ROUNDINGS_PER_RANGE = 10
    private val ROUNDINGS = listOf(1f, 2f, 5f)
    private val STEPS_FROM_ZERO = listOf(1f, 1.5f, 2f, 3f, 4f, 5f, 6f, 8f)

    /**
     * @param margin the least space between the values and either end
     * @param rounding the start, middle and end are multiples of this, or null to pick one that suits the range
     */
    fun of(values: List<Float>, margin: Float, minimumRange: Float, rounding: Float? = null): Range<Float> {
        val lowest = values.minOrNull() ?: 0f
        val highest = values.maxOrNull() ?: 0f
        val range = maxOf(minimumRange, highest - lowest + margin * 2)
        val multiple = rounding ?: roundUp(range / ROUNDINGS_PER_RANGE, ROUNDINGS)
        val middle = ((lowest + highest) / 2).roundNearest(multiple)
        val distanceToEnd = maxOf(minimumRange / 2, highest + margin - middle, middle - lowest + margin)
        val roundedDistance = ceil(distanceToEnd / multiple) * multiple
        return Range(middle - roundedDistance, middle + roundedDistance)
    }

    /**
     * @param maximum the highest value to include, must be greater than 0
     * @return a range from 0 to at least the maximum, with a round middle and end
     */
    fun fromZero(maximum: Float): Range<Float> {
        return Range(0f, roundUp(maximum / 2, STEPS_FROM_ZERO) * 2)
    }

    /**
     * @param minimum the least space between labels, must be greater than 0
     */
    fun getLabelSpacing(minimum: Float): Float {
        return roundUp(minimum, ROUNDINGS)
    }

    private fun roundUp(value: Float, multiples: List<Float>): Float {
        val magnitude = 10f.pow(floor(log10(value)))
        return multiples.map { it * magnitude }.firstOrNull { it >= value } ?: (10 * magnitude)
    }
}

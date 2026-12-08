package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.sol.science.oceanography.Tide
import java.time.Duration
import kotlin.math.absoluteValue

/**
 * Removes the pairs of a high and low tide which are so close in time and height that the water is effectively slack,
 * as happens where shallow water flattens a tide.
 */
object SmallDoubleTideFilter {

    private val maxDuration = Duration.ofHours(2)
    private const val MAX_HEIGHT_DIFFERENCE_METERS = 0.05f

    /**
     * @param tides in time order, with heights in meters
     */
    fun filter(tides: List<Tide>): List<Tide> {
        val filtered = tides.toMutableList()
        var index = findSmallestPair(filtered)
        while (index != null) {
            filtered.subList(index, index + 2).clear()
            index = findSmallestPair(filtered)
        }
        return filtered
    }

    private fun findSmallestPair(tides: List<Tide>): Int? {
        return (0 until tides.lastIndex)
            .filter {
                Duration.between(tides[it].time, tides[it + 1].time) < maxDuration &&
                        heightDifference(tides[it], tides[it + 1]) < MAX_HEIGHT_DIFFERENCE_METERS
            }
            .minByOrNull { heightDifference(tides[it], tides[it + 1]) }
    }

    private fun heightDifference(first: Tide, second: Tide): Float {
        return ((first.height ?: 0f) - (second.height ?: 0f)).absoluteValue
    }
}

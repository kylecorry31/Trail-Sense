package com.kylecorry.trail_sense.tools.tides.ui

import kotlin.math.max
import kotlin.math.min

object TideLabelPlacement {

    /**
     * Centers labels on their positions, shifting the ones that would overlap or go past the start or end
     * @param centers the preferred center of each label, in ascending order
     * @return the left side of each label. They only fit when the widths and spacing add up to at most the space
     * between start and end.
     */
    fun getLefts(centers: List<Float>, widths: List<Float>, start: Float, end: Float, spacing: Float): List<Float> {
        val lefts = mutableListOf<Float>()
        var minimum = start
        for (i in centers.indices) {
            lefts.add(max(centers[i] - widths[i] / 2, minimum))
            minimum = lefts[i] + widths[i] + spacing
        }

        var maximum = end
        for (i in lefts.indices.reversed()) {
            lefts[i] = min(lefts[i], maximum - widths[i])
            maximum = lefts[i] - spacing
        }
        return lefts
    }
}

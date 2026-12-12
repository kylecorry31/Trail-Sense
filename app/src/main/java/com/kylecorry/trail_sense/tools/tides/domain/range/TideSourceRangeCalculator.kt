package com.kylecorry.trail_sense.tools.tides.domain.range

import com.kylecorry.sol.math.Range
import com.kylecorry.trail_sense.tools.tides.domain.TideSource

class TideSourceRangeCalculator {
    fun getRange(source: TideSource): Range<Float> {
        val lows = source.tides.filter { !it.isHigh }.mapNotNull { it.height }
        val highs = source.tides.filter { it.isHigh }.mapNotNull { it.height }
        var min = lows.minByOrNull { it }
        var max = highs.maxByOrNull { it }

        if (min == null) {
            min = (max ?: 1f) - 1f
        }

        if (max == null) {
            max = min + 1f
        }

        return Range(min, max)
    }
}

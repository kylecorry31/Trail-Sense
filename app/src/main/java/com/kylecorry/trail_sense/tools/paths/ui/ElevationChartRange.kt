package com.kylecorry.trail_sense.tools.paths.ui

import com.kylecorry.sol.math.Range
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.DistanceUnits
import com.kylecorry.trail_sense.shared.views.chart.RoundedChartRange

object ElevationChartRange {

    /**
     * All values and the returned range are in meters
     * @param units the units that the start, middle and end of the range are round numbers in
     */
    fun of(elevations: List<Float>, margin: Float, minimumRange: Float, units: DistanceUnits): Range<Float> {
        val toUnits = { meters: Float -> Distance.meters(meters).convertTo(units).value }
        val range = RoundedChartRange.of(elevations.map(toUnits), toUnits(margin), toUnits(minimumRange))
        return Range(
            Distance.from(range.start, units).meters().value,
            Distance.from(range.end, units).meters().value
        )
    }
}

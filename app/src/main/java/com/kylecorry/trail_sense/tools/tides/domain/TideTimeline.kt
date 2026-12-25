package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.sol.math.Range
import com.kylecorry.sol.math.interpolation.Interpolation
import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.units.Reading
import java.time.Duration
import java.time.Instant

/**
 * The tides over several days, predicted ahead of time so that any moment in them can be looked up quickly
 * @param waterLevels in time order, not empty
 * @param tides in time order
 * @param knownHeightTimes the times when a water level is a real height, otherwise it only gives the shape of the tide
 */
class TideTimeline(
    val source: TideSource,
    val waterLevels: List<Reading<Float>>,
    val waterLevelRange: Range<Float>,
    val tides: List<TideListEntry>,
    val daylight: List<DaylightPeriod>,
    val hasPredictions: Boolean,
    private val knownHeightTimes: List<Range<Instant>>
) {

    fun covers(start: Instant, end: Instant): Boolean {
        return start >= waterLevels.first().time && end <= waterLevels.last().time
    }

    fun getWaterLevel(time: Instant): Float {
        tides.firstOrNull { it.tide.time.toInstant() == time }?.tide?.height?.let { return it }
        val index = waterLevels.binarySearchBy(time) { it.time }
        if (index >= 0) {
            return waterLevels[index].value
        }
        val next = (-index - 1).coerceIn(1, waterLevels.lastIndex)
        val start = waterLevels[next - 1]
        val end = waterLevels[next]
        val percent = Duration.between(start.time, time).toMillis().toFloat() /
                Duration.between(start.time, end.time).toMillis()
        return Interpolation.lerp(percent, start.value, end.value, shouldClamp = true)
    }

    fun isHeightKnown(time: Instant): Boolean {
        return knownHeightTimes.any { time in it }
    }

    fun getNextTide(time: Instant): Tide? {
        return tides.firstOrNull { it.tide.time.toInstant() > time }?.tide
    }
}

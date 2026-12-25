package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.sol.science.astronomy.SunTimesMode
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyService
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class DaylightCalculator(private val astronomy: AstronomyService = AstronomyService()) {

    /**
     * @param end the last day to include
     * @return the days and nights in order, where the first and last ones are cut off by the dates
     */
    fun getPeriods(location: Coordinate, start: LocalDate, end: LocalDate): List<DaylightPeriod> {
        val zone = ZoneId.systemDefault()
        val startTime = start.atStartOfDay(zone)
        val endTime = end.plusDays(1).atStartOfDay(zone).toInstant()

        val changes = generateSequence(start) { it.plusDays(1) }
            .takeWhile { it <= end }
            .flatMap {
                val sun = astronomy.getSunTimes(location, SunTimesMode.Actual, it)
                listOfNotNull(
                    sun.rise?.let { rise -> rise.toInstant() to true },
                    sun.set?.let { set -> set.toInstant() to false }
                )
            }
            .sortedBy { it.first }
            .toList()

        val isDayAtStart = changes.firstOrNull()?.second?.not() ?: astronomy.isSunUp(location, startTime)
        val periods = mutableListOf<DaylightPeriod>()
        var periodStart: Instant = startTime.toInstant()
        var isDay = isDayAtStart
        for ((time, isDayAfter) in changes) {
            if (isDayAfter == isDay) {
                continue
            }
            periods.add(DaylightPeriod(periodStart, time, isDay))
            periodStart = time
            isDay = isDayAfter
        }
        periods.add(DaylightPeriod(periodStart, endTime, isDay))
        return periods
    }
}

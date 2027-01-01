package com.kylecorry.trail_sense.tools.climate.infrastructure.temperatures.calculators

import com.kylecorry.sol.math.Range
import com.kylecorry.sol.science.astronomy.Astronomy
import com.kylecorry.sol.science.astronomy.SunTimesMode
import com.kylecorry.sol.time.Time
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Reading
import com.kylecorry.sol.units.Temperature
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime

internal class DailyTemperatureCalculator(
    private val location: Coordinate,
    private val dailyTemperatureRangeProvider: suspend (location: Coordinate, date: LocalDate) -> Range<Temperature>
) : ITemperatureCalculator {

    // WHY: Days in the device's time zone can have no solar noon or two of them when it doesn't match the location
    private val solarZone = ZoneOffset.ofTotalSeconds(Time.getSolarTimeOffset(location.longitude).seconds.toInt())
    private val offset = Duration.ofHours(3)
    private val maxLowBeforeNoon = Duration.ofHours(12)
    private val turningPoints = mutableMapOf<LocalDate, List<TurningPoint>>()
    private val ranges = mutableMapOf<LocalDate, Range<Temperature>>()

    override suspend fun calculate(time: ZonedDateTime): Temperature {
        val instant = time.toInstant()
        val date = instant.atZone(solarZone).toLocalDate()
        val nearby = (-1L..1L).flatMap { getTurningPoints(date.plusDays(it)) }
        val (previous, next) = nearby.zipWithNext().first { instant < it.second.time }

        val calculator = if (next.isHigh) {
            SineTemperatureCalculator(getReading(previous), getReading(next))
        } else {
            QuadraticTemperatureCalculator(getReading(next), getReading(previous))
        }

        return calculator.calculate(time)
    }

    private fun getTurningPoints(date: LocalDate): List<TurningPoint> {
        return turningPoints.getOrPut(date) {
            val sun = Astronomy.getSunEvents(date.atStartOfDay(solarZone), location, SunTimesMode.Actual)
            val noon = sun.transit?.toInstant() ?: date.atTime(LocalTime.NOON).toInstant(solarZone)
            val earliestLow = noon.minus(maxLowBeforeNoon)
            val sunrise = sun.rise?.toInstant()?.takeIf { it >= earliestLow && it < noon }

            listOf(
                TurningPoint(sunrise ?: earliestLow, date, isHigh = false),
                TurningPoint(noon.plus(offset), date, isHigh = true)
            )
        }
    }

    private suspend fun getReading(point: TurningPoint): Reading<Temperature> {
        val range = ranges.getOrPut(point.date) {
            dailyTemperatureRangeProvider.invoke(location, point.date)
        }
        return Reading(if (point.isHigh) range.end else range.start, point.time)
    }

    private class TurningPoint(val time: Instant, val date: LocalDate, val isHigh: Boolean)
}

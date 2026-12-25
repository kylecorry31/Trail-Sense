package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.sol.math.Range
import com.kylecorry.sol.math.interpolation.Interpolation
import com.kylecorry.sol.math.optimization.GoldenSearchExtremaFinder
import com.kylecorry.sol.math.trigonometry.Trigonometry
import com.kylecorry.sol.science.oceanography.Oceanography
import com.kylecorry.sol.science.oceanography.TidalHarmonic
import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.science.oceanography.TideType
import com.kylecorry.sol.time.Time
import com.kylecorry.sol.time.Time.atEndOfDay
import com.kylecorry.sol.units.Reading
import com.kylecorry.trail_sense.shared.extensions.range
import com.kylecorry.trail_sense.tools.tides.domain.range.TideSourceRangeCalculator
import com.kylecorry.trail_sense.tools.tides.domain.waterlevel.TideWaterLevelCalculatorFactory
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.max
import kotlin.math.min

/**
 * @param harmonics the tide model's harmonics near the source, only used by the tide model
 */
class TidePredictor(
    private val source: TideSource,
    harmonics: List<TidalHarmonic> = emptyList()
) {

    private val maxSearchIterations = 10
    private val filterPadding = Duration.ofHours(12)
    private val enteredTideSnapWindow = Duration.ofMinutes(10)
    private val calculator = TideWaterLevelCalculatorFactory().create(source, harmonics)
    private val hasPredictions = !source.usesHarmonics || harmonics.isNotEmpty()

    fun getTides(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<Tide> {
        val start = date.atStartOfDay().atZone(zone)
        val end = date.plusDays(1).atStartOfDay().atZone(zone)
        val extremaFinder = GoldenSearchExtremaFinder(30.0, 1.0)
        val tides = if (source.usesHarmonics) {
            // WHY: A pair of tides to remove can straddle midnight
            SmallDoubleTideFilter.filter(
                Oceanography.getTides(
                    calculator,
                    start.minus(filterPadding),
                    end.plus(filterPadding),
                    extremaFinder
                )
            )
        } else {
            Oceanography.getTides(calculator, start, end, extremaFinder).map(::snapToEnteredTide)
        }
        return tides.filter { it.time.toLocalDate() == date }
    }

    private fun snapToEnteredTide(found: Tide): Tide {
        // WHY: The extrema search stops within a few minutes of the peak, so entered tide times need to be restored
        val entered = source.tides.firstOrNull {
            it.isHigh == found.isHigh && Duration.between(it.time, found.time).abs() <= enteredTideSnapWindow
        } ?: return found
        return entered.copy(height = entered.height ?: found.height)
    }

    fun getWaterLevel(time: ZonedDateTime): Float {
        return calculator.calculate(time)
    }

    fun getWaterLevels(date: LocalDate): List<Reading<Float>> {
        return Time.getReadings(
            date,
            ZoneId.systemDefault(),
            Duration.ofMinutes(10)
        ) {
            getWaterLevel(it)
        }
    }

    fun getRange(): Range<Float> {
        return TideSourceRangeCalculator().getRange(source)
    }

    /**
     * @param end the last day to include
     */
    fun getWaterLevelRange(start: LocalDate, end: LocalDate): Range<Float> {
        val zone = ZoneId.systemDefault()
        val levels = Time.getReadings(
            start.atStartOfDay(zone),
            end.plusDays(1).atStartOfDay(zone),
            Duration.ofHours(1)
        ) {
            getWaterLevel(it)
        }
        return levels.map { it.value }.range() ?: getRange()
    }

    /**
     * Entered tides without a height are given one to draw the curve, so the water level around them isn't a real height
     */
    fun getKnownHeightTimes(): List<Range<Instant>> {
        if (source.usesHarmonics) {
            return listOf(Range(Instant.MIN, Instant.MAX))
        }
        val tidesWithHeights = source.tides.filter { it.height != null }.map { it to it }
        val pairsWithHeights = source.tides.sortedBy { it.time }.zipWithNext().filter { (first, second) ->
            first.height != null && second.height != null && areConsecutive(first, second)
        }
        return (tidesWithHeights + pairsWithHeights).map { (first, second) ->
            Range(first.time.toInstant(), second.time.toInstant())
        }
    }

    fun getCurrentTideData(time: ZonedDateTime): CurrentTideData {
        val level = getWaterLevel(time)
        val isLevelKnown = source.usesHarmonics || isWithinTideTimes(time)
        return CurrentTideData(level.takeIf { isLevelKnown }, getCurrentTide(time), isRising(time))
    }

    fun getDailyTideData(date: LocalDate): DailyTideData {
        val levels = getWaterLevels(date)
        val range = getRange()
        val actualRange = levels.map { it.value }.range()

        val finalRange = if (source.usesHarmonics) {
            actualRange ?: range
        } else {
            Range(
                min(actualRange?.start ?: range.start, range.start),
                max(actualRange?.end ?: range.end, range.end)
            )
        }

        return DailyTideData(levels, getTides(date), finalRange, hasPredictions)
    }

    fun isWithinTideTimes(time: ZonedDateTime): Boolean {
        val sortedTides = source.tides.sortedBy { it.time }
        for (i in 0 until sortedTides.lastIndex) {
            if (sortedTides[i].time <= time && sortedTides[i + 1].time >= time) {
                return areConsecutive(sortedTides[i], sortedTides[i + 1])
            }
        }
        return false
    }

    private fun areConsecutive(first: Tide, second: Tide): Boolean {
        val period = Duration.between(first.time, second.time)
        val maxPeriod = Time.hours(180 / source.principalFrequency + 3.0)
        return first.isHigh != second.isHigh && period <= maxPeriod
    }

    fun getCurrentTide(time: ZonedDateTime): TideType? {
        val next = getNextTide(time) ?: return null
        val timeToNextTide = Duration.between(time, next.time)
        val closeToNextTide = timeToNextTide < Duration.ofHours(2)
        val farFromNextTide = timeToNextTide > Duration.ofHours(4)
        val nextIsHigh = next.isHigh
        val nextIsLow = !next.isHigh
        val isNearHigh = (nextIsHigh && closeToNextTide) || (nextIsLow && farFromNextTide)
        val isNearLow = (nextIsLow && closeToNextTide) || (nextIsHigh && farFromNextTide)
        return if (isNearHigh) {
            TideType.High
        } else if (isNearLow) {
            TideType.Low
        } else {
            null
        }
    }

    fun getPhase(time: ZonedDateTime): Float? {
        // WHY: Tide phase angles are High = 0, Falling = 90, Low = 180, Rising = 270
        val next = getNextTide(time) ?: return null
        val previous =
            getPreviousTide(time, type = if (next.isHigh) TideType.Low else TideType.High)
                ?: return null

        val total = Duration.between(previous.time, next.time).toMillis().toDouble()
        val delta = Duration.between(previous.time, time).toMillis().toDouble()
        val progress = (delta / total).toFloat()
        return if (next.isHigh) {
            Trigonometry.normalizeAngle(Interpolation.map(progress, 0f, 1f, 180f, 360f))
        } else {
            Interpolation.map(progress, 0f, 1f, 0f, 180f)
        }
    }

    fun isRising(time: ZonedDateTime): Boolean {
        return getNextTide(time)?.isHigh ?: false
    }

    private fun getNextTide(
        time: ZonedDateTime,
        iteration: Int = 0,
        type: TideType? = null
    ): Tide? {
        if (iteration >= maxSearchIterations) {
            return null
        }
        val isTypeHigh = if (type == null) {
            null
        } else {
            type == TideType.High
        }
        val todayTides = getTides(time.toLocalDate())
        val next =
            todayTides.firstOrNull { it.time >= time && (isTypeHigh == null || it.isHigh == isTypeHigh) }
        return next ?: getNextTide(
            time.toLocalDate().plusDays(1).atStartOfDay().atZone(time.zone),
            iteration + 1,
            type
        )
    }

    private fun getPreviousTide(
        time: ZonedDateTime,
        iteration: Int = 0,
        type: TideType? = null
    ): Tide? {
        if (iteration >= maxSearchIterations) {
            return null
        }
        val isTypeHigh = if (type == null) {
            null
        } else {
            type == TideType.High
        }
        val todayTides = getTides(time.toLocalDate())
        val previous =
            todayTides.lastOrNull { it.time <= time && (isTypeHigh == null || it.isHigh == isTypeHigh) }
        return previous ?: getPreviousTide(
            time.toLocalDate().minusDays(1).atEndOfDay().atZone(time.zone),
            iteration + 1,
            type
        )
    }
}

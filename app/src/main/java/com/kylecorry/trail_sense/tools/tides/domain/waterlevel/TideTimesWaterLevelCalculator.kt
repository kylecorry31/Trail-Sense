package com.kylecorry.trail_sense.tools.tides.domain.waterlevel

import com.kylecorry.sol.math.MathExtensions.toRadians
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.math.optimization.GoldenSearchExtremaFinder
import com.kylecorry.sol.science.oceanography.Oceanography
import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.science.oceanography.waterlevel.IWaterLevelCalculator
import com.kylecorry.sol.science.oceanography.waterlevel.RuleOfTwelfthsWaterLevelCalculator
import com.kylecorry.sol.time.Time.hours
import com.kylecorry.sol.time.Time.toZonedDateTime
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * @param tides in time order, not empty, all with heights in meters
 * @param principalFrequency in degrees per hour
 * @param estimateAroundTide creates an estimate of the water level which is anchored to the given tide
 */
class TideTimesWaterLevelCalculator(
    private val tides: List<Tide>,
    private val range: Range<Float>,
    private val principalFrequency: Float,
    private val estimateAroundTide: (Tide) -> IWaterLevelCalculator
) : IWaterLevelCalculator {

    private val extremaFinder = GoldenSearchExtremaFinder(30.0, 1.0)
    private val piecewise by lazy { createPiecewiseCalculator() }

    override fun calculate(time: ZonedDateTime): Float {
        if (time < MIN_TIME || time > MAX_TIME) {
            return 0f
        }
        return piecewise.calculate(time)
    }

    private fun createPiecewiseCalculator(): IWaterLevelCalculator {
        val before = Range(MIN_TIME, tides.first().time) to getCalculatorBefore(tides.first())
        val after = Range(tides.last().time, MAX_TIME) to getCalculatorAfter(tides.last())
        val between = tides.zipWithNext().map { (first, second) ->
            Range(first.time, second.time) to getCalculatorBetween(first, second)
        }
        return PiecewiseWaterLevelCalculator(listOf(before, after) + between)
    }

    private fun getCalculatorBefore(tide: Tide): IWaterLevelCalculator {
        val estimate = estimateAroundTide(tide)
        val lastTideBefore = getLastTideBefore(estimate, tide.time, tide.isHigh)
        if (lastTideBefore?.time == tide.time && lastTideBefore.height == tide.height) {
            return estimate
        }

        val lastOtherTideBefore = getLastTideBefore(estimate, tide.time, !tide.isHigh)
        val gapStart = lastOtherTideBefore?.time ?: tide.time
        return PiecewiseWaterLevelCalculator(
            listOf(
                Range(MIN_TIME, gapStart) to estimate,
                Range(gapStart, tide.time) to RuleOfTwelfthsWaterLevelCalculator(lastOtherTideBefore ?: tide, tide)
            )
        )
    }

    private fun getCalculatorAfter(tide: Tide): IWaterLevelCalculator {
        val estimate = estimateAroundTide(tide)
        val nextTideAfter = getNextTideAfter(estimate, tide.time, tide.isHigh)
        if (nextTideAfter?.time == tide.time && nextTideAfter.height == tide.height) {
            return estimate
        }

        val nextOtherTideAfter = getNextTideAfter(estimate, tide.time, !tide.isHigh)
        val gapEnd = nextOtherTideAfter?.time ?: tide.time
        return PiecewiseWaterLevelCalculator(
            listOf(
                Range(tide.time, gapEnd) to RuleOfTwelfthsWaterLevelCalculator(tide, nextOtherTideAfter ?: tide),
                Range(gapEnd, MAX_TIME) to estimate
            )
        )
    }

    private fun getCalculatorBetween(first: Tide, second: Tide): IWaterLevelCalculator {
        if (!hasGap(first, second)) {
            return RuleOfTwelfthsWaterLevelCalculator(first, second)
        }

        val calculators = mutableListOf<Pair<Range<ZonedDateTime>, IWaterLevelCalculator>>()

        val start = if (first.isHigh == second.isHigh) {
            val nextTime = first.time.plus(hours(180 / principalFrequency.toDouble()))
            val nextHeight = if (first.isHigh) range.start else range.end
            val nextTide = Tide(nextTime, !first.isHigh, nextHeight)
            calculators.add(
                Range(first.time, nextTime) to RuleOfTwelfthsWaterLevelCalculator(first, nextTide)
            )
            nextTide
        } else {
            first
        }

        calculators.add(
            Range(start.time, second.time) to GapWaterLevelCalculator(start, second, principalFrequency.toRadians())
        )

        return PiecewiseWaterLevelCalculator(calculators)
    }

    private fun hasGap(first: Tide, second: Tide): Boolean {
        val period = Duration.between(first.time, second.time)
        val maxPeriod = hours(180 / principalFrequency.toDouble() + 3.0)
        return first.isHigh == second.isHigh || period > maxPeriod
    }

    private fun getLastTideBefore(calculator: IWaterLevelCalculator, time: ZonedDateTime, isHigh: Boolean): Tide? {
        val tides = getTides(calculator, time.minusDays(2), time)
        return tides.filter { it.isHigh == isHigh }.maxByOrNull { it.time }
    }

    private fun getNextTideAfter(calculator: IWaterLevelCalculator, time: ZonedDateTime, isHigh: Boolean): Tide? {
        val tides = getTides(calculator, time, time.plusDays(2))
        return tides.filter { it.isHigh == isHigh }.minByOrNull { it.time }
    }

    private fun getTides(calculator: IWaterLevelCalculator, start: ZonedDateTime, end: ZonedDateTime): List<Tide> {
        return Oceanography.getTides(calculator, start, end, extremaFinder)
    }

    companion object {
        private val MIN_TIME = LocalDate.of(2000, 1, 1).atStartOfDay().toZonedDateTime()
        private val MAX_TIME = LocalDate.of(3000, 1, 1).atStartOfDay().toZonedDateTime()
    }
}

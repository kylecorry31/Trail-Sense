package com.kylecorry.trail_sense.tools.tides.infrastructure.commands

import com.kylecorry.luna.cache.MemoryLRUCache
import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.tools.tides.domain.DailyTideData
import com.kylecorry.trail_sense.tools.tides.domain.DaylightCalculator
import com.kylecorry.trail_sense.tools.tides.domain.TideListEntry
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import com.kylecorry.trail_sense.tools.tides.domain.TideTimeline
import com.kylecorry.trail_sense.tools.tides.infrastructure.TideService
import java.time.LocalDate

class LoadTideTimelineCommand(private val tideService: TideService) {

    private val days = MemoryLRUCache<Pair<TideSource, LocalDate>, DailyTideData>(CACHED_DAYS)
    private val typicalRanges = MemoryLRUCache<TideSource, Range<Float>>(1)
    private val daylightCalculator = DaylightCalculator()

    /**
     * @param location where to get the daylight times, or null if it isn't known
     */
    suspend fun execute(source: TideSource, date: LocalDate, location: Coordinate?): TideTimeline = onDefault {
        val predictor = tideService.getPredictor(source)
        val start = date.minusDays(DAYS_AROUND_DATE)
        val end = date.plusDays(DAYS_AROUND_DATE)
        val days = getDays(source, start, DAYS_AROUND_DATE * 2 + 1)
        // WHY: The range covers a spring and neap tide so the scale stays the same from day to day
        val typicalRange = typicalRanges.getOrPut(source) {
            val today = LocalDate.now()
            predictor.getWaterLevelRange(today.minusDays(DAYS_IN_RANGE / 2), today.plusDays(DAYS_IN_RANGE / 2))
        }
        val ranges = days.map { it.waterLevelRange } + typicalRange
        TideTimeline(
            source,
            days.flatMap { it.waterLevels },
            Range(ranges.minOf { it.start }, ranges.maxOf { it.end }),
            days.flatMap { TideListEntry.from(it.tides, source) },
            location?.let { daylightCalculator.getPeriods(it, start, end) } ?: emptyList(),
            days.any { it.hasPredictions },
            predictor.getKnownHeightTimes()
        )
    }

    suspend fun getTides(source: TideSource, start: LocalDate, days: Long): List<Pair<LocalDate, List<TideListEntry>>> =
        onDefault {
            getDays(source, start, days).mapIndexed { i, day ->
                start.plusDays(i.toLong()) to TideListEntry.from(day.tides, source)
            }
        }

    private suspend fun getDays(source: TideSource, start: LocalDate, count: Long): List<DailyTideData> {
        val predictor = tideService.getPredictor(source)
        return (0 until count).map {
            val date = start.plusDays(it)
            days.getOrPut(source to date) { predictor.getDailyTideData(date) }
        }
    }

    private companion object {
        const val DAYS_AROUND_DATE = 2L
        const val DAYS_IN_RANGE = 30L
        const val CACHED_DAYS = 30
    }
}

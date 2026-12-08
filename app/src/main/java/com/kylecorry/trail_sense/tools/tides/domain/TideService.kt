package com.kylecorry.trail_sense.tools.tides.domain

import android.content.Context
import com.kylecorry.luna.cache.MemoryCachedValue
import com.kylecorry.luna.cache.MemoryLRUCache
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.math.interpolation.Interpolation
import com.kylecorry.sol.math.optimization.GoldenSearchExtremaFinder
import com.kylecorry.sol.math.trigonometry.Trigonometry
import com.kylecorry.sol.science.oceanography.Oceanography
import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.science.oceanography.TideType
import com.kylecorry.sol.time.Time
import com.kylecorry.sol.time.Time.atEndOfDay
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Reading
import com.kylecorry.trail_sense.shared.sensors.LocationSubsystem
import com.kylecorry.trail_sense.tools.tides.domain.range.TideTableRangeCalculator
import com.kylecorry.trail_sense.tools.tides.domain.waterlevel.TideTableWaterLevelCalculator
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class TideService(private val context: Context) {

    private val maxSearchIterations = 10
    private val filterPadding = Duration.ofHours(12)

    private val locationSubsystem by lazy { LocationSubsystem.getInstance(context) }

    private val locationKeyCache = MemoryCachedValue<Coordinate>(duration = Duration.ofSeconds(10))
    private val cache =
        MemoryLRUCache<Pair<TideTable, Coordinate?>, TideTableWaterLevelCalculator>(100)

    suspend fun getTides(
        table: TideTable,
        date: LocalDate,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<Tide> {
        val start = date.atStartOfDay().toZonedDateTime(zone)
        val end = date.plusDays(1).atStartOfDay().toZonedDateTime(zone)
        val waterLevelCalculator = getTableCalculator(table)
        val extremaFinder = GoldenSearchExtremaFinder(30.0, 1.0)
        val tides = if (table.usesHarmonics) {
            // WHY: A pair of tides to remove can straddle midnight
            SmallDoubleTideFilter.filter(
                Oceanography.getTides(
                    waterLevelCalculator,
                    start.minus(filterPadding),
                    end.plus(filterPadding),
                    extremaFinder
                )
            )
        } else {
            Oceanography.getTides(waterLevelCalculator, start, end, extremaFinder)
        }
        return tides.filter { it.time.toLocalDate() == date }
    }

    private fun LocalDateTime.toZonedDateTime(zone: ZoneId): ZonedDateTime {
        return ZonedDateTime.of(this, zone)
    }

    suspend fun getWaterLevel(table: TideTable, time: ZonedDateTime): Float {
        return getTableCalculator(table).calculate(time)
    }

    suspend fun getWaterLevels(table: TideTable, date: LocalDate): List<Reading<Float>> {
        return Time.getReadings(
            date,
            ZoneId.systemDefault(),
            Duration.ofMinutes(10)
        ) {
            getWaterLevel(table, it)
        }
    }

    suspend fun getRange(table: TideTable): Range<Float> {
        return TideTableRangeCalculator().getRange(table)
    }

    suspend fun isWithinTideTable(
        table: TideTable,
        time: ZonedDateTime = ZonedDateTime.now()
    ): Boolean {
        val sortedTides = table.tides.sortedBy { it.time }
        for (i in 0 until sortedTides.lastIndex) {
            if (sortedTides[i].time <= time && sortedTides[i + 1].time >= time) {
                val period = Duration.between(sortedTides[i].time, sortedTides[i + 1].time)
                val maxPeriod = Time.hours(180 / table.principalFrequency + 3.0)
                return !(sortedTides[i].isHigh == sortedTides[i + 1].isHigh || period > maxPeriod)
            }
        }
        return false
    }

    suspend fun getCurrentTide(
        table: TideTable,
        time: ZonedDateTime = ZonedDateTime.now()
    ): TideType? {
        val next = getNextTide(table, time) ?: return null
        val timeToNextTide = Duration.between(time, next.time)
        val closeToNextTide = timeToNextTide < Duration.ofHours(2)
        val farFromNextTide = timeToNextTide > Duration.ofHours(4)
        val nextIsHigh = next.isHigh
        val nextIsLow = !next.isHigh
        return if ((nextIsHigh && closeToNextTide) || (nextIsLow && farFromNextTide)) {
            TideType.High
        } else if ((nextIsLow && closeToNextTide) || (nextIsHigh && farFromNextTide)) {
            TideType.Low
        } else {
            null
        }
    }

    suspend fun getPhase(
        table: TideTable,
        time: ZonedDateTime = ZonedDateTime.now()
    ): Float? {
        // WHY: Tide phase angles are High = 0, Falling = 90, Low = 180, Rising = 270
        val next = getNextTide(table, time) ?: return null
        val previous =
            getPreviousTide(table, time, type = if (next.isHigh) TideType.Low else TideType.High)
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

    suspend fun isRising(table: TideTable, time: ZonedDateTime = ZonedDateTime.now()): Boolean {
        return getNextTide(table, time)?.isHigh ?: false
    }

    suspend fun getLocation(table: TideTable): Coordinate? {
        val calculator = getTableCalculator(table)
        return calculator.location
    }

    private suspend fun getNextTide(
        table: TideTable,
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
        val todayTides = getTides(table, time.toLocalDate())
        val next =
            todayTides.firstOrNull { it.time >= time && (isTypeHigh == null || it.isHigh == isTypeHigh) }
        return next ?: getNextTide(
            table,
            time.toLocalDate().plusDays(1).atStartOfDay().atZone(time.zone),
            iteration + 1,
            type
        )
    }

    private suspend fun getPreviousTide(
        table: TideTable,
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
        val todayTides = getTides(table, time.toLocalDate())
        val previous =
            todayTides.lastOrNull { it.time <= time && (isTypeHigh == null || it.isHigh == isTypeHigh) }
        return previous ?: getPreviousTide(
            table,
            time.toLocalDate().minusDays(1).atEndOfDay().atZone(time.zone),
            iteration + 1,
            type
        )
    }

    private suspend fun getTableCalculator(table: TideTable): TideTableWaterLevelCalculator {
        // WHY: Automatic nearby tides use the current location because it is not stored in the table
        val key = table to if (table.isAutomaticNearbyTide) {
            locationKeyCache.getOrPut { TideLocationKey.of(locationSubsystem.location) }
        } else {
            null
        }
        return cache.getOrPut(key) {
            val calculator = TideTableWaterLevelCalculator(context, table)
            // WHY: Precompute once to populate all of the calculator lookups
            calculator.calculateSuspend(ZonedDateTime.now())
            calculator
        }
    }
}

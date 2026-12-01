package com.kylecorry.trail_sense.tools.climate.infrastructure

import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.math.interpolation.Interpolator
import com.kylecorry.sol.math.interpolation.LocalNewtonInterpolator
import com.kylecorry.sol.time.Time.daysUntil
import java.time.LocalDate
import java.time.Month

class MonthlyValueInterpolator {

    private val interpolatorCache =
        object : LinkedHashMap<CacheKey, Interpolator>(MAX_CACHE_SIZE, LOAD_FACTOR, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CacheKey, Interpolator>?): Boolean {
                return size > MAX_CACHE_SIZE
            }
        }

    fun interpolate(date: LocalDate, monthlyValues: Map<Month, Float>): Float {
        val midYear = LocalDate.of(date.year, Month.JULY, 1)
        val interpolator = synchronized(interpolatorCache) {
            interpolatorCache.getOrPut(date.year to monthlyValues) { createInterpolator(midYear, monthlyValues) }
        }
        return interpolator.interpolate(midYear.daysUntil(date).toFloat())
    }

    private fun createInterpolator(midYear: LocalDate, monthlyValues: Map<Month, Float>): Interpolator {
        val dates = listOf(
            Month.JANUARY,
            Month.FEBRUARY,
            Month.MARCH,
            Month.APRIL,
            Month.MAY,
            Month.JUNE,
            Month.JULY,
            Month.AUGUST,
            Month.SEPTEMBER,
            Month.OCTOBER,
            Month.NOVEMBER,
            Month.DECEMBER
        ).map {
            LocalDate.of(midYear.year, it, 15)
        }.toMutableList()
        dates.add(0, LocalDate.of(midYear.year - 1, Month.DECEMBER, 15))
        dates.add(0, LocalDate.of(midYear.year - 1, Month.NOVEMBER, 15))
        dates.add(LocalDate.of(midYear.year + 1, Month.JANUARY, 15))
        dates.add(LocalDate.of(midYear.year + 1, Month.FEBRUARY, 15))
        val points = dates.map {
            val value = monthlyValues[it.month] ?: 0f
            Vector2(midYear.daysUntil(it).toFloat(), value)
        }
        return LocalNewtonInterpolator(points, 3)
    }

    private companion object {
        const val MAX_CACHE_SIZE = 20
        const val LOAD_FACTOR = 0.75f
    }
}

private typealias CacheKey = Pair<Int, Map<Month, Float>>

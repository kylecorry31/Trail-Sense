package com.kylecorry.trail_sense.tools.pedometer.domain

import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyLong
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.sol.math.arithmetic.Arithmetic
import com.kylecorry.trail_sense.tools.pedometer.domain.abstractions.IStepTrackerRepository
import com.kylecorry.trail_sense.tools.pedometer.infrastructure.IPedometerPreferences
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock

/**
 * Recording steps into time buckets and totaling them.
 * Generated: 1 to 20 batches of steps at any time in one day, not in order.
 */
class StepTrackerServicePropertyTest {

    private val date = LocalDate.of(2026, 6, 14)
    private val zone = ZoneId.of("UTC")

    private data class Walk(val time: Instant, val steps: Long)

    // Steps taken at various times of one day, which may arrive out of order
    private fun anyWalks() = anyValue {
        val midnight = date.atStartOfDay(zone).toInstant()
        List(anyInt(1, 20).value) {
            Walk(midnight.plusSeconds(anyLong(0L, 86_399L).value), anyLong(1L, 10_000L).value)
        }
    }

    // Stands in for the database, with a single tracking period. Unused operations fail loudly.
    private class InMemoryRepository : IStepTrackerRepository {
        private var period: StepTrackingPeriod? = null
        private val buckets = mutableMapOf<Long, StepCountBucket>()

        override suspend fun getStepTrackingPeriods() = listOfNotNull(getOpenStepTrackingPeriod())
        override suspend fun getOpenStepTrackingPeriod() =
            period?.copy(stepCountBuckets = buckets.values.toList())

        override suspend fun getStepCountBuckets(startTime: Instant, endTime: Instant) =
            buckets.values.filter { it.startTime < endTime && it.endTime > startTime }

        override suspend fun upsertStepTrackingPeriod(period: StepTrackingPeriod): Long {
            this.period = period.copy(id = 1)
            return 1
        }

        override suspend fun upsertStepCountBucket(bucket: StepCountBucket): Long {
            val id = if (bucket.id == 0L) buckets.size + 1L else bucket.id
            buckets[id] = bucket.copy(id = id)
            return id
        }

        override suspend fun deleteStepTrackingPeriod(period: StepTrackingPeriod) = error("Not used")
        override suspend fun deleteBucketsInPeriod(periodId: Long) = error("Not used")
        override suspend fun setMinimumPeriodStartTime(startTime: Instant) = error("Not used")
        override suspend fun deleteBucketsOlderThan(endTime: Instant) = error("Not used")
        override suspend fun deleteEmptyClosedPeriods() = error("Not used")
    }

    // Adds every walk through the real service
    private fun record(walks: List<Walk>): StepTrackerService {
        val service = StepTrackerService(InMemoryRepository(), mock(stubOnly = true), mock<IPedometerPreferences>(stubOnly = true))
        runBlocking {
            walks.forEach { service.addSteps(it.steps, it.time, Duration.ZERO) }
        }
        return service
    }

    @Test
    fun `no steps are lost or counted twice`() {
        checkThat(anyWalks()).satisfies { walks ->
            val period = runBlocking { record(walks).getOpenStepTrackingPeriod() }
            period?.steps == walks.sumOf { it.steps }
        }
    }

    // Splitting by hour rounds, so it may differ by one step
    @Test
    fun `the hourly counts add up to the daily total`() {
        checkThat(anyWalks()).satisfies { walks ->
            val hours = runBlocking { record(walks).getHourlyStepCounts(date, zone) }
            val hourlySteps = hours.sumOf { it.steps }.toDouble()
            val walkedSteps = walks.sumOf { it.steps }.toDouble()
            Arithmetic.isCloseTo(hourlySteps, walkedSteps, tolerance = 1.0)
        }
    }
}

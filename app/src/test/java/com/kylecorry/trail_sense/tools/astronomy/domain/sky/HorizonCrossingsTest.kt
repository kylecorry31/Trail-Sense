package com.kylecorry.trail_sense.tools.astronomy.domain.sky

import com.kylecorry.sol.math.Range
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyTransition
import java.time.Duration
import java.time.Instant

internal class HorizonCrossingsTest {

    private val start = Instant.parse("2025-01-01T00:00:00Z")
    private val end = hour(24)

    @Test
    fun isUpBetweenRiseAndSet() {
        val crossings = HorizonCrossings(start, end, listOf(rise(7), set(16)), false)

        assertFalse(crossings.isUp(hour(6)))
        assertTrue(crossings.isUp(hour(12)))
        assertFalse(crossings.isUp(hour(17)))
        assertEquals(listOf(Range(hour(7), hour(16))), crossings.periodsUp)
    }

    @Test
    fun includesPeriodsThatContinuePastTheEnds() {
        val crossings = HorizonCrossings(start, end, listOf(set(4), rise(17)), true)

        assertEquals(
            listOf(Range(start, hour(4)), Range(hour(17), end)),
            crossings.periodsUp
        )
    }

    @Test
    fun hasOnePeriodWhenItNeverSets() {
        val crossings = HorizonCrossings(start, end, emptyList(), true)

        assertEquals(listOf(Range(start, end)), crossings.periodsUp)
        assertNull(crossings.getNext(hour(12)))
    }

    @Test
    fun hasNoPeriodsWhenItNeverRises() {
        val crossings = HorizonCrossings(start, end, emptyList(), false)

        assertTrue(crossings.periodsUp.isEmpty())
        assertFalse(crossings.isUp(hour(12)))
        assertNull(crossings.getPeriodNear(hour(12)))
    }

    @Test
    fun getsTheNextCrossing() {
        val crossings = HorizonCrossings(start, end, listOf(rise(7), set(16)), false)

        assertEquals(rise(7), crossings.getNext(hour(2)))
        assertEquals(set(16), crossings.getNext(hour(7)))
        assertNull(crossings.getNext(hour(16)))
    }

    @Test
    fun getsThePeriodNearATime() {
        val crossings = HorizonCrossings(start, end, listOf(rise(1), set(5), rise(10), set(20)), false)
        val first = Range(hour(1), hour(5))
        val second = Range(hour(10), hour(20))

        assertEquals(first, crossings.getPeriodNear(hour(3)))
        assertEquals(first, crossings.getPeriodNear(hour(7)))
        assertEquals(second, crossings.getPeriodNear(hour(11)))
        assertEquals(second, crossings.getPeriodNear(hour(22)))
    }

    private fun hour(hour: Long): Instant = start + Duration.ofHours(hour)

    private fun rise(hour: Long) = HorizonCrossing(hour(hour), AstronomyTransition.Rise)

    private fun set(hour: Long) = HorizonCrossing(hour(hour), AstronomyTransition.Set)
}

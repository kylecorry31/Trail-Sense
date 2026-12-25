package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.sol.math.Range
import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.units.Reading
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.Instant
import java.time.ZoneOffset

class TideTimelineTest {

    @ParameterizedTest
    @CsvSource("0, 1", "5, 2", "10, 3", "15, 2.5", "20, 2", "-5, 1", "25, 2")
    fun getWaterLevel(minutes: Long, expected: Float) {
        assertEquals(expected, timeline.getWaterLevel(time(minutes)), 0.001f)
    }

    @ParameterizedTest
    @CsvSource("0, 20, true", "5, 15, true", "-1, 10, false", "10, 21, false")
    fun covers(start: Long, end: Long, expected: Boolean) {
        assertEquals(expected, timeline.covers(time(start), time(end)))
    }

    @Test
    fun usesEnteredHeightBetweenSamples() {
        val entered = Tide.high(time(5).atZone(ZoneOffset.UTC), 4f)
        val withEnteredTide = TideTimeline(
            TideSource(1, listOf(entered)),
            timeline.waterLevels,
            Range(1f, 4f),
            listOf(TideListEntry(entered, false)),
            emptyList(),
            true,
            listOf(Range(time(5), time(5)))
        )
        assertEquals(4f, withEnteredTide.getWaterLevel(time(5)))
    }

    @Test
    fun getNextTide() {
        assertEquals(high, timeline.getNextTide(time(5)))
        assertEquals(low, timeline.getNextTide(time(10)))
        assertNull(timeline.getNextTide(time(20)))
    }

    @Test
    fun isHeightKnown() {
        assertFalse(timeline.isHeightKnown(time(4)))
        assertTrue(timeline.isHeightKnown(time(5)))
        assertTrue(timeline.isHeightKnown(time(10)))
        assertFalse(timeline.isHeightKnown(time(11)))
    }

    private val high = Tide.high(time(10).atZone(ZoneOffset.UTC), 3f)
    private val low = Tide.low(time(20).atZone(ZoneOffset.UTC), 2f)
    private val timeline = TideTimeline(
        TideSource(1, listOf(high, low)),
        listOf(Reading(1f, time(0)), Reading(3f, time(10)), Reading(2f, time(20))),
        Range(1f, 3f),
        listOf(high, low).map { TideListEntry(it, false) },
        emptyList(),
        true,
        listOf(Range(time(5), time(10)))
    )

    private fun time(minutes: Long): Instant = Instant.ofEpochSecond(minutes * 60)
}

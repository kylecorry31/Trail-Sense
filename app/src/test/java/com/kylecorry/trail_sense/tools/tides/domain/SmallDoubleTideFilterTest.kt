package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.sol.science.oceanography.Tide
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

class SmallDoubleTideFilterTest {

    private val start = ZonedDateTime.of(2027, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC)

    @Test
    fun `removes small double tide`() {
        val tides = listOf(tide(0, true, 1f), tide(360, false, 0f), tide(400, true, 0.01f), tide(430, false, 0.005f))

        assertEquals(listOf(tides[0], tides[1]), SmallDoubleTideFilter.filter(tides))
    }

    @Test
    fun `keeps large double tide`() {
        val tides = listOf(tide(0, true, 1f), tide(90, false, 0.9f), tide(180, true, 1f))

        assertEquals(tides, SmallDoubleTideFilter.filter(tides))
    }

    @Test
    fun `keeps small tides far apart`() {
        val tides = listOf(tide(0, true, 0.02f), tide(360, false, 0f), tide(720, true, 0.02f))

        assertEquals(tides, SmallDoubleTideFilter.filter(tides))
    }

    private fun tide(minutes: Long, isHigh: Boolean, height: Float): Tide {
        return Tide(start.plusMinutes(minutes), isHigh, height)
    }
}

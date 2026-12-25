package com.kylecorry.trail_sense.tools.tides.ui

import com.kylecorry.sol.math.Range
import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.units.Reading
import com.kylecorry.trail_sense.tools.tides.domain.TideListEntry
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import com.kylecorry.trail_sense.tools.tides.domain.TideTimeline
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class TidesScreenTest {

    private val noon = Instant.parse("2024-06-21T12:00:00Z")
    private val source = TideSource(1, emptyList())
    private val otherSource = TideSource(2, emptyList())
    private val timeline = timeline(source)

    @Test
    fun isLoadingUntilTheTidesAreReady() {
        assertEquals(TidesScreen.Loading, from(null, null))
        assertEquals(TidesScreen.Loading, from(source, null))
        assertEquals(TidesScreen.Loading, from(source, timeline(otherSource)))
    }

    @Test
    fun keepsThePreviousScreenWhileTheSameSourceLoads() {
        val previous = ready()

        assertSame(previous, from(source, timeline, noon.plus(Duration.ofDays(3)), previous))
        assertEquals(TidesScreen.Loading, from(otherSource, timeline, previous = previous))
        assertEquals(TidesScreen.Loading, from(null, timeline, previous = previous))
    }

    @Test
    fun showsWhenThereAreNoTides() {
        val screen = from(source, timeline(source, hasPredictions = false))

        assertEquals(TidesScreen.NoTides(source), screen)
        assertEquals(screen, from(source, null, previous = screen))
        assertEquals(TidesScreen.Loading, from(otherSource, null, previous = screen))
    }

    @Test
    fun showsTheTideAtTheTime() {
        val screen = ready(noon.plusSeconds(3600))

        assertEquals(2f, screen.level, 0.001f)
        assertTrue(screen.hasHeight)
        assertFalse(ready(noon.minusSeconds(3600)).hasHeight)
    }

    @Test
    fun timeUntilTheNextTideMatchesTheDisplayedMinutes() {
        assertEquals(Duration.ofMinutes(120), ready(noon.plusSeconds(59)).timeUntilNextTide)
        assertNull(ready(noon.plusSeconds(10000)).timeUntilNextTide)
    }

    @Test
    fun isMovedByTheUserUnlessTheClockTicks() {
        val later = noon.plusSeconds(600)

        assertFalse(ready(later, isNow = true).isMovedByUser(ready(noon, isNow = true)))
        assertFalse(ready(noon, isNow = false).isMovedByUser(ready(noon, isNow = true)))
        assertTrue(ready(later, isNow = false).isMovedByUser(ready(noon, isNow = true)))
        assertTrue(ready(later, isNow = true).isMovedByUser(ready(noon, isNow = false)))
        val otherTide = TidesScreen.Ready(timeline(otherSource), later, true)
        assertTrue(otherTide.isMovedByUser(ready(noon, isNow = true)))
    }

    private fun from(
        source: TideSource?,
        timeline: TideTimeline?,
        time: Instant = noon,
        previous: TidesScreen = TidesScreen.Loading
    ) = TidesScreen.from(source, timeline, time, true, previous)

    private fun ready(time: Instant = noon, isNow: Boolean = true) = TidesScreen.Ready(timeline, time, isNow)

    private fun timeline(source: TideSource, hasPredictions: Boolean = true) = TideTimeline(
        source,
        listOf(
            Reading(1f, noon.minus(Duration.ofDays(1))),
            Reading(1f, noon),
            Reading(3f, noon.plusSeconds(7200)),
            Reading(1f, noon.plus(Duration.ofDays(1)))
        ),
        Range(1f, 3f),
        listOf(TideListEntry(Tide.high(noon.plusSeconds(7200).atZone(ZoneOffset.UTC), 3f), true)),
        emptyList(),
        hasPredictions,
        listOf(Range(noon, noon.plusSeconds(7200)))
    )
}

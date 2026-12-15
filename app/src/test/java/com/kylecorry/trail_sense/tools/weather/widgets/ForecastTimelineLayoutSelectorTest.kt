package com.kylecorry.trail_sense.tools.weather.widgets

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class ForecastTimelineLayoutSelectorTest {

    private val selector = ForecastTimelineLayoutSelector(3, 1f)

    @Test
    fun showsAtLeastOneEntryWithoutNamesWhenThereIsNoRoom() {
        val layout = selector.getLayout(0f)

        assertEquals(ForecastTimelineEntryLayout(showConditionNames = false, entriesPerPeriod = 1), layout)
    }

    @Test
    fun showsOnlyTheEntriesThatFit() {
        val heights = selector.getBreakpointHeights().sorted()

        val entries = heights.drop(1).map { selector.getLayout(it).entriesPerPeriod }

        assertEquals(listOf(1, 2, 3, 3), entries)
    }

    @Test
    fun showsNamesOnlyWhenEveryEntryFitsWithThem() {
        val heights = selector.getBreakpointHeights().sorted()

        assertTrue(heights.dropLast(1).none { selector.getLayout(it).showConditionNames })
        assertTrue(selector.getLayout(heights.last()).showConditionNames)
    }

    @Test
    fun largerFontsNeedMoreHeight() {
        val large = ForecastTimelineLayoutSelector(3, 1.5f)

        assertTrue(large.getBreakpointHeights().max() > selector.getBreakpointHeights().max())
    }

    @Test
    fun smallerFontsDoNotShrinkTheRows() {
        val small = ForecastTimelineLayoutSelector(3, 0.8f)

        assertEquals(selector.getBreakpointHeights(), small.getBreakpointHeights())
    }

    @Test
    fun aSingleEntryHasOnlyOneCompactSize() {
        val single = ForecastTimelineLayoutSelector(1, 1f)

        assertEquals(3, single.getBreakpointHeights().size)
    }
}

package com.kylecorry.trail_sense.tools.weather.widgets

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class ForecastTimelineLayoutSelectorTest {

    private val layouts = ForecastTimelineLayoutSelector(1f).getLayouts()

    @Test
    fun showsMoreAsTheHeightGrows() {
        assertEquals(
            listOf(
                ForecastTimelineLayout(showTime = false, conditionLines = 0),
                ForecastTimelineLayout(showTime = true, conditionLines = 0),
                ForecastTimelineLayout(showTime = true, conditionLines = 1),
                ForecastTimelineLayout(showTime = true, conditionLines = 2)
            ),
            layouts.toSortedMap().values.toList()
        )
    }

    @Test
    fun hasALayoutForTheSmallestWidget() {
        assertEquals(ForecastTimelineLayout(showTime = false, conditionLines = 0), layouts[0f])
    }

    @Test
    fun largerFontsNeedMoreHeight() {
        val large = ForecastTimelineLayoutSelector(1.5f).getLayouts()

        assertTrue(large.keys.max() > layouts.keys.max())
    }

    @Test
    fun smallerFontsDoNotShrinkTheRows() {
        assertEquals(layouts, ForecastTimelineLayoutSelector(0.8f).getLayouts())
    }
}

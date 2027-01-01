package com.kylecorry.trail_sense.tools.weather.widgets

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class ForecastTimelineLayoutSelectorTest {

    private val layouts = ForecastTimelineLayoutSelector(1f).getLayouts()

    @Test
    fun `shows more as the height grows`() {
        assertEquals(
            listOf(
                Triple(0, 12f, 0f),
                Triple(0, 16f, 0f),
                Triple(0, 20f, 0f),
                Triple(0, 28f, 0f),
                Triple(0, 28f, 4f),
                Triple(0, 28f, 4f),
                Triple(1, 28f, 4f),
                Triple(2, 28f, 4f)
            ),
            layouts.toSortedMap().values.map { Triple(it.conditionLines, it.iconSizeDp, it.iconMarginDp) }
        )
    }

    @Test
    fun `shrinks the icon for the smallest widget`() {
        assertEquals(12f, layouts.getValue(0f).iconSizeDp)
    }

    @Test
    fun `larger fonts need more height`() {
        val large = ForecastTimelineLayoutSelector(1.5f).getLayouts()

        assertTrue(large.keys.max() > layouts.keys.max())
    }

    @Test
    fun `smaller fonts do not shrink the rows`() {
        assertEquals(layouts, ForecastTimelineLayoutSelector(0.8f).getLayouts())
    }
}

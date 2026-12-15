package com.kylecorry.trail_sense.tools.weather.widgets

import kotlin.math.max

internal data class ForecastTimelineEntryLayout(val showConditionNames: Boolean, val entriesPerPeriod: Int)

internal class ForecastTimelineLayoutSelector(private val mostEntries: Int, fontScale: Float) {

    private val textScale = max(1f, fontScale)
    private val headerHeight = PERIOD_TIME_HEIGHT_DP * textScale + WIDGET_PADDING_DP
    private val compactEntryHeight = COMPACT_ENTRY_HEIGHT_DP * textScale
    private val namedEntryHeight = NAMED_ENTRY_HEIGHT_DP * textScale

    fun getBreakpointHeights(): Set<Float> {
        val compact = (1..mostEntries).map { headerHeight + it * compactEntryHeight }
        return (compact + (headerHeight + mostEntries * namedEntryHeight)).toSet() + 0f
    }

    fun getLayout(heightDp: Float): ForecastTimelineEntryLayout {
        val available = heightDp - headerHeight
        if (available >= mostEntries * namedEntryHeight) {
            return ForecastTimelineEntryLayout(showConditionNames = true, mostEntries)
        }
        val compactEntries = (available / compactEntryHeight).toInt().coerceIn(1, mostEntries)
        return ForecastTimelineEntryLayout(showConditionNames = false, compactEntries)
    }

    private companion object {
        const val WIDGET_PADDING_DP = 22f
        const val PERIOD_TIME_HEIGHT_DP = 20f
        const val COMPACT_ENTRY_HEIGHT_DP = 26f
        const val NAMED_ENTRY_HEIGHT_DP = 41f
    }
}

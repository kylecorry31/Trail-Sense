package com.kylecorry.trail_sense.tools.weather.widgets

import kotlin.math.max

/**
 * @param conditionLines 0 to hide the condition's name
 */
internal data class ForecastTimelineLayout(val showTime: Boolean, val conditionLines: Int)

internal class ForecastTimelineLayoutSelector(fontScale: Float) {

    private val textScale = max(1f, fontScale)

    /**
     * @return each layout by the smallest height in dp it can be used at, where the icon and the chance are always shown
     */
    fun getLayouts(): Map<Float, ForecastTimelineLayout> {
        return LAYOUTS.associateBy { getHeight(it) } + (0f to SMALLEST_LAYOUT)
    }

    private fun getHeight(layout: ForecastTimelineLayout): Float {
        val lines = CHANCE_LINES + layout.conditionLines + if (layout.showTime) 1 else 0
        return PADDING_DP + ICON_HEIGHT_DP + lines * LINE_HEIGHT_DP * textScale
    }

    companion object {
        private val SMALLEST_LAYOUT = ForecastTimelineLayout(showTime = false, conditionLines = 0)
        val LARGEST_LAYOUT = ForecastTimelineLayout(showTime = true, conditionLines = 2)
        private val LAYOUTS = listOf(
            ForecastTimelineLayout(showTime = true, conditionLines = 0),
            ForecastTimelineLayout(showTime = true, conditionLines = 1),
            LARGEST_LAYOUT
        )
        private const val PADDING_DP = 24f
        private const val ICON_HEIGHT_DP = 36f
        private const val LINE_HEIGHT_DP = 20f
        private const val CHANCE_LINES = 1
    }
}

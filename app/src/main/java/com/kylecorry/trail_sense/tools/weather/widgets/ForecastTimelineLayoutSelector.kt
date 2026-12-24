package com.kylecorry.trail_sense.tools.weather.widgets

import kotlin.math.max

/**
 * @param conditionLines 0 to hide the condition's name
 */
internal data class ForecastTimelineLayout(
    val conditionLines: Int,
    val iconSizeDp: Float = 28f,
    val verticalPaddingDp: Float = 8f,
    val iconMarginDp: Float = 4f
)

internal class ForecastTimelineLayoutSelector(fontScale: Float) {

    private val textScale = max(1f, fontScale)

    /**
     * @return each layout by the smallest height in dp it can be used at, where the time, icon, and chance are always shown
     */
    fun getLayouts(): Map<Float, ForecastTimelineLayout> {
        return LAYOUTS.associateBy { getHeight(it) } + (0f to SMALLEST_LAYOUT)
    }

    private fun getHeight(layout: ForecastTimelineLayout): Float {
        val lines = TIME_AND_CHANCE_LINES + layout.conditionLines
        return WIDGET_PADDING_DP + 2 * layout.verticalPaddingDp + layout.iconSizeDp + 2 * layout.iconMarginDp +
                lines * LINE_HEIGHT_DP * textScale
    }

    companion object {
        private val SMALLEST_LAYOUT = compact(iconSizeDp = 12f)
        val LARGEST_LAYOUT = ForecastTimelineLayout(conditionLines = 2)
        private val LAYOUTS = listOf(
            compact(iconSizeDp = 16f),
            compact(iconSizeDp = 20f),
            compact(iconSizeDp = 28f),
            ForecastTimelineLayout(conditionLines = 0, verticalPaddingDp = 0f),
            ForecastTimelineLayout(conditionLines = 0),
            ForecastTimelineLayout(conditionLines = 1),
            LARGEST_LAYOUT
        )
        private const val WIDGET_PADDING_DP = 8f
        private const val LINE_HEIGHT_DP = 20f
        private const val TIME_AND_CHANCE_LINES = 2

        private fun compact(iconSizeDp: Float) =
            ForecastTimelineLayout(conditionLines = 0, iconSizeDp, verticalPaddingDp = 0f, iconMarginDp = 0f)
    }
}

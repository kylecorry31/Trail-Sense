package com.kylecorry.trail_sense.tools.tides.ui

import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.andromeda.views.chart.data.AreaChartLayer
import com.kylecorry.andromeda.views.chart.data.ScatterChartLayer
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.math.interpolation.Interpolation.norm
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.time.Time.hoursUntil
import com.kylecorry.sol.units.Reading
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.CustomUiUtils.getPrimaryColor
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.colors.AppColor
import com.kylecorry.trail_sense.shared.views.chart.ChartStyle
import com.kylecorry.trail_sense.shared.views.chart.data.DottedGridChartLayer
import com.kylecorry.trail_sense.shared.views.chart.label.HourChartLabelFormatter
import java.time.Instant


class TideChart(private val chart: Chart) {

    private val formatter = FormatService.getInstance(chart.context)
    private val tideFormatter = TideFormatService(chart.context)

    private var startTime = Instant.now()
    private var waterLevels = emptyList<Reading<Float>>()
    private var waterLevelRange = Range(0f, 0f)
    private var highlightedLevel: Reading<Float>? = null

    private val levelColor = if (UserPreferences(chart.context).useDynamicColors) {
        Resources.getPrimaryColor(chart.context)
    } else {
        AppColor.Blue.color
    }

    private val highlight = ScatterChartLayer(
        emptyList(),
        Resources.androidTextColorPrimary(chart.context),
        8f
    )

    private val level = AreaChartLayer(
        emptyList(),
        levelColor,
        levelColor.withAlpha(ChartStyle.FILL_ALPHA),
        lineThickness = ChartStyle.LINE_THICKNESS_DP
    )

    private val labels = TideLabelChartLayer(chart.context)

    init {
        chart.configureYAxis(
            labelCount = 0,
            drawGridLines = false,
            minimum = 0f,
            maximum = 1f,
        )

        chart.configureXAxis(
            labelCount = TIME_LABEL_COUNT,
            drawGridLines = false,
            labelFormatter = HourChartLabelFormatter(chart.context) { startTime }
        )

        chart.emptyText = chart.context.getString(R.string.no_data)

        chart.plot(DottedGridChartLayer(chart.context, verticalLineCount = TIME_LABEL_COUNT), level, highlight, labels)

        chart.setShouldRerenderEveryCycle(false)

        chart.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop) {
                update()
            }
        }
    }

    /**
     * @param tides the tides to label, with a null height when it isn't known
     */
    fun plot(data: List<Reading<Float>>, range: Range<Float>, tides: List<Tide>) {
        val first = data.firstOrNull()?.time
        startTime = first
        waterLevels = data
        waterLevelRange = range
        labels.labels = tides.map {
            TideLabel(
                startTime.hoursUntil(it.time.toInstant()),
                it.isHigh,
                formatter.formatTime(it.time.toLocalTime(), includeSeconds = false),
                it.height?.let(tideFormatter::formatHeight)
            )
        }
        update()
    }

    fun highlight(point: Reading<Float>, range: Range<Float>) {
        highlightedLevel = point
        waterLevelRange = range
        update()
    }

    fun removeHighlight() {
        highlightedLevel = null
        update()
    }

    private fun update() {
        val padding = getPaddingPercent()
        level.data = convert(waterLevels, waterLevelRange, padding)
        labels.data = level.data
        highlight.data = convert(listOfNotNull(highlightedLevel), waterLevelRange, padding)
        chart.invalidate()
    }

    /**
     * @return the space to leave above and below the curve, as a percent of the water level range
     */
    private fun getPaddingPercent(): Float {
        val context = chart.context
        val plotHeight = chart.height - Resources.dp(context, CHART_MARGINS_DP) - Resources.sp(context, TIME_LABEL_SP)
        if (labels.labels.isEmpty() || plotHeight <= 0f) {
            return DEFAULT_PADDING_PERCENT
        }
        val padding = labels.fitTo(plotHeight)
        return (padding / (plotHeight - 2 * padding)).coerceAtLeast(DEFAULT_PADDING_PERCENT)
    }

    private fun convert(readings: List<Reading<Float>>, range: Range<Float>, padding: Float): List<Vector2> {
        val totalRange = range.end - range.start
        val rangeDelta = (totalRange * padding).coerceAtLeast(0.2f)
        return Chart.getDataFromReadings(readings, startTime) {
            norm(it, range.start - rangeDelta, range.end + rangeDelta)
        }
    }

    private companion object {
        const val TIME_LABEL_COUNT = 7
        const val DEFAULT_PADDING_PERCENT = 0.25f

        // WHY: The chart doesn't expose the margins or text size it uses around its data
        const val CHART_MARGINS_DP = 20f
        const val TIME_LABEL_SP = 10f
    }
}

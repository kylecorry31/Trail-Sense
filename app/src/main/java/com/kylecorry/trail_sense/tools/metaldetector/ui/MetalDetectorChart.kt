package com.kylecorry.trail_sense.tools.metaldetector.ui

import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.sol.math.Range
import com.kylecorry.trail_sense.R
import kotlin.math.absoluteValue

class MetalDetectorChart(private val chart: Chart) {

    private val readings = MetalReadingChartLayer(chart.context)

    init {
        chart.emptyText = chart.context.getString(R.string.no_data)
        chart.plot(readings)
        chart.setShouldRerenderEveryCycle(false)
    }

    /**
     * @param reference the field strength without metal, or null when the detector isn't calibrated
     * @param threshold the change in field strength that counts as metal
     */
    fun plot(data: List<Float>, reference: Float?, threshold: Float) {
        val center = reference ?: data.average().toFloat()
        val largestChange = data.maxOfOrNull { (it - center).absoluteValue } ?: 0f
        val height = maxOf(largestChange, threshold, MIN_CHANGE) * MARGIN

        chart.configureYAxis(
            minimum = center - height,
            maximum = center + height,
            labelCount = 0,
            drawGridLines = false
        )
        chart.configureXAxis(
            minimum = 0f,
            maximum = data.lastIndex.coerceAtLeast(1) * ROOM_FOR_LATEST_POINT,
            labelCount = 0,
            drawGridLines = false
        )

        readings.normalRange = reference?.let { Range(it - threshold, it + threshold) }
        readings.data = Chart.indexedData(data)

        chart.invalidate()
    }

    private companion object {
        const val MIN_CHANGE = 20f
        const val MARGIN = 1.1f
        const val ROOM_FOR_LATEST_POINT = 1.02f
    }
}

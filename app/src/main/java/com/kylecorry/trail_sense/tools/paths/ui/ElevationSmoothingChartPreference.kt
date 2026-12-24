package com.kylecorry.trail_sense.tools.paths.ui

import android.content.Context
import android.util.AttributeSet
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.andromeda.views.chart.data.AreaChartLayer
import com.kylecorry.andromeda.views.chart.data.LineChartLayer
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.units.DistanceUnits
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.CustomUiUtils.getPrimaryColor
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.colors.AppColor
import com.kylecorry.trail_sense.shared.views.chart.ChartStyle
import com.kylecorry.trail_sense.shared.views.chart.DottedYAxis
import com.kylecorry.trail_sense.shared.views.chart.label.DistanceChartLabelFormatter
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint

class ElevationSmoothingChartPreference(context: Context, attributeSet: AttributeSet) :
    Preference(context, attributeSet) {

    private val units = UserPreferences(context).baseDistanceUnits
    private val formatService = FormatService.getInstance(context)

    private val rawLine = LineChartLayer(emptyList(), AppColor.Gray.color.withAlpha(100))
    private val smoothedLine = AreaChartLayer(
        emptyList(),
        Resources.getPrimaryColor(context),
        Resources.getPrimaryColor(context).withAlpha(ChartStyle.FILL_ALPHA),
        lineThickness = ChartStyle.LINE_THICKNESS_DP
    )
    private val elevationFormatter = DistanceChartLabelFormatter(formatService, DistanceUnits.Meters, units, false)
    private var chart: Chart? = null
    private var yAxis: DottedYAxis? = null

    init {
        layoutResource = R.layout.preference_elevation_smoothing_chart
        isSelectable = false
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        holder.itemView.isClickable = false

        val chart = holder.findViewById(R.id.chart) as Chart
        chart.configureXAxis(
            labelCount = 4,
            drawGridLines = false,
            labelFormatter = DistanceChartLabelFormatter(
                formatService,
                DistanceUnits.Meters,
                units,
                true
            )
        )
        val yAxis = DottedYAxis(chart)
        chart.plot(yAxis.grid, rawLine, smoothedLine)
        chart.setShouldRerenderEveryCycle(false)
        this.chart = chart
        this.yAxis = yAxis
        updateYAxis()
    }

    fun releaseChart() {
        chart = null
        yAxis = null
    }

    fun setPath(path: List<PathPoint>) {
        rawLine.data = getPlotPoints(path)
        updateYAxis()
    }

    fun plot(smoothedPath: List<PathPoint>) {
        smoothedLine.data = getPlotPoints(smoothedPath)
        updateYAxis()
    }

    private fun updateYAxis() {
        val elevations = (rawLine.data + smoothedLine.data).map { it.y }
        if (elevations.isEmpty()) return
        val range = ElevationChartRange.of(elevations, margin = 0f, minimumRange = 10f, units)
        smoothedLine.fillTo = range.start
        yAxis?.configure(range, elevationFormatter::format)
    }

    private fun getPlotPoints(path: List<PathPoint>): List<Vector2> {
        var distance = 0f
        return path.mapIndexed { index, point ->
            if (index != 0) {
                distance += path[index - 1].coordinate.distanceTo(point.coordinate)
            }
            Vector2(distance, point.elevation ?: 0f)
        }
    }
}

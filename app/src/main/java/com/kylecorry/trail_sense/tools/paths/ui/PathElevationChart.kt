package com.kylecorry.trail_sense.tools.paths.ui

import android.graphics.Color
import androidx.annotation.ColorInt
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.andromeda.views.chart.data.AreaChartLayer
import com.kylecorry.andromeda.views.chart.data.ChartLayer
import com.kylecorry.andromeda.views.chart.data.LineChartLayer
import com.kylecorry.andromeda.views.chart.data.ScatterChartLayer
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.math.interpolation.Interpolation
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.DistanceUnits
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.colors.AppColor
import com.kylecorry.trail_sense.shared.views.chart.ChartSlideListener
import com.kylecorry.trail_sense.shared.views.chart.ChartStyle
import com.kylecorry.trail_sense.shared.views.chart.DottedYAxis
import com.kylecorry.trail_sense.shared.views.chart.data.MarkerChartLayer
import com.kylecorry.trail_sense.shared.views.chart.label.DistanceChartLabelFormatter
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import kotlin.math.absoluteValue

class PathElevationChart(private val chart: Chart) {

    private val units = UserPreferences(chart.context).baseDistanceUnits
    private val formatter = FormatService.getInstance(chart.context)

    private val yAxis = DottedYAxis(chart)
    private val elevationFormatter = DistanceChartLabelFormatter(formatter, DistanceUnits.Meters, units, false)

    private var _path = emptyList<PathPoint>()
    private var _elevationIndex = emptyList<Int>()
    private var _elevations = emptyList<Vector2>()
    private var highlightedPointId: Long? = null

    private val marker = MarkerChartLayer(chart.context)

    private val highlight = ScatterChartLayer(
        emptyList(),
        Resources.androidTextColorPrimary(chart.context),
        ChartStyle.POINT_DIAMETER_DP
    )

    init {
        chart.configureXAxis(
            labelCount = 4,
            drawGridLines = false,
            labelFormatter = DistanceChartLabelFormatter(
                formatter,
                DistanceUnits.Meters,
                units,
                true
            )
        )

        chart.emptyText = chart.context.getString(R.string.no_data)

        chart.setShouldRerenderEveryCycle(false)
    }

    fun setOnPointClickListener(listener: (point: PathPoint) -> Unit) {
        chart.setOnTouchListener(
            ChartSlideListener(chart, onTap = { x -> getNearestPoint(x)?.let(listener) }) { x ->
                getNearestPoint(x)?.takeIf { it.id != highlightedPointId }?.let(listener)
            }
        )
    }

    fun plot(path: List<PathPoint>, @ColorInt color: Int) {
        val elevations = getElevationPlotPoints(path)

        val range = ElevationChartRange.of(elevations.map { it.first.y }, margin = 10f, minimumRange = 100f, units)
        yAxis.configure(range, elevationFormatter::format)

        val layers = mutableListOf<ChartLayer>(yAxis.grid)

        var currentLayer = mutableListOf<Vector2>()
        var currentSteepness = elevations.firstOrNull()?.second ?: Steepness.Low

        elevations.forEach {
            if (it.second == currentSteepness) {
                currentLayer.add(it.first)
            } else {
                currentLayer.add(it.first)
                layers.add(getSlopeChart(currentLayer, currentSteepness, range.start))
                currentLayer = mutableListOf(it.first)
                currentSteepness = it.second
            }
        }

        if (currentLayer.isNotEmpty()) {
            layers.add(getSlopeChart(currentLayer, currentSteepness, range.start))
        }

        _elevations = elevations.map { it.first }

        layers.add(
            LineChartLayer(
                _elevations,
                color,
                ChartStyle.LINE_THICKNESS_DP
            )
        )

        layers.add(marker)
        layers.add(highlight)

        chart.plot(layers)

        chart.invalidate()
    }

    fun highlight(point: PathPoint) {
        highlightedPointId = point.id
        val idx = _path.indexOf(point)
        if (idx == -1) {
            return
        }
        val pointIndex = _elevationIndex.indexOf(idx)
        if (pointIndex == -1) {
            return
        }
        setHighlight(_elevations[pointIndex])
    }

    fun highlight(distanceAlongPath: Distance) {
        val x = distanceAlongPath.meters().value
        val after = _elevations.indexOfFirst { it.x >= x }
        val position = when (after) {
            -1 -> _elevations.lastOrNull()
            0 -> _elevations.first()
            else -> {
                val start = _elevations[after - 1]
                val end = _elevations[after]
                val percent = (x - start.x) / (end.x - start.x)
                Vector2(x, Interpolation.lerp(percent, start.y, end.y))
            }
        } ?: return
        setHighlight(position)
    }

    fun removeHighlight() {
        highlightedPointId = null
        setHighlight(null)
    }

    private fun setHighlight(position: Vector2?) {
        highlight.data = listOfNotNull(position)
        marker.data = highlight.data
        chart.invalidate()
    }

    private fun getNearestPoint(distance: Float): PathPoint? {
        val nearest = _elevations.indices.minByOrNull { (_elevations[it].x - distance).absoluteValue } ?: return null
        return _path[_elevationIndex[nearest]]
    }

    private fun getSlopeChart(
        data: List<Vector2>,
        steepness: Steepness,
        bottom: Float
    ): ChartLayer {
        return AreaChartLayer(
            data,
            Color.TRANSPARENT,
            getColor(steepness).withAlpha(STEEPNESS_FILL_ALPHA),
            initialFillTo = bottom
        )
    }

    private fun getElevationPlotPoints(path: List<PathPoint>): List<Pair<Vector2, Steepness>> {
        _path = path
        val elevationIndex = mutableListOf<Int>()
        val points = mutableListOf<Pair<Vector2, Steepness>>()
        var distance = 0f
        path.forEachIndexed { index, point ->
            if (index != 0) {
                distance += path[index - 1].coordinate.distanceTo(point.coordinate)
            }

            if (point.elevation != null) {
                points.add(Vector2(distance, point.elevation) to getSteepness(point.slope))
                elevationIndex.add(index)
            }
        }
        _elevationIndex = elevationIndex
        return points
    }

    @ColorInt
    private fun getColor(steepness: Steepness): Int {
        return when (steepness) {
            Steepness.Low -> AppColor.Green.color
            Steepness.Medium -> AppColor.Yellow.color
            Steepness.High -> AppColor.Red.color
        }
    }

    private fun getSteepness(slope: Float): Steepness {
        return when {
            slope.absoluteValue <= 10f -> Steepness.Low
            slope.absoluteValue <= 25f -> Steepness.Medium
            else -> Steepness.High
        }
    }

    private enum class Steepness {
        Low,
        Medium,
        High
    }

    companion object {
        private const val STEEPNESS_FILL_ALPHA = 204
    }
}

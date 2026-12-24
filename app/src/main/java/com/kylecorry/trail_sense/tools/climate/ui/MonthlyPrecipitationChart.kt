package com.kylecorry.trail_sense.tools.climate.ui

import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.DistanceUnits
import com.kylecorry.trail_sense.shared.colors.AppColor
import com.kylecorry.trail_sense.shared.views.chart.MonthChartAxis
import com.kylecorry.trail_sense.shared.views.chart.data.BarChartLayer
import com.kylecorry.trail_sense.shared.views.chart.data.MarkerChartLayer
import java.time.Month


class MonthlyPrecipitationChart(
    private val chart: Chart,
    private val marker: MarkerChartLayer
) {

    private val unselectedColor =
        Resources.androidTextColorPrimary(chart.context).withAlpha(70)

    private val unselectedBars = BarChartLayer(emptyList(), unselectedColor, unselectedColor)

    private val selectedBar = BarChartLayer(
        emptyList(),
        AppColor.Blue.color,
        AppColor.Blue.color
    )

    fun plot(data: Map<Month, Distance>, units: DistanceUnits, selected: Month) {
        val values = data.map {
            Vector2(it.key.value.toFloat(), it.value.convertTo(units).value)
        }
        val range = Chart.getYRange(
            values,
            Distance.from(0.5f, DistanceUnits.Inches).convertTo(units).value,
            Distance.from(1f, DistanceUnits.Inches).convertTo(units).value
        )
        chart.configureYAxis(
            labelCount = 0,
            drawGridLines = false,
            minimum = 0f,
            maximum = range.end
        )
        MonthChartAxis.configure(chart)

        val (selectedValues, unselectedValues) = values.partition { it.x.toInt() == selected.value }
        unselectedBars.data = unselectedValues
        selectedBar.data = selectedValues
        marker.data = selectedValues
        chart.plot(marker, unselectedBars, selectedBar)
    }
}

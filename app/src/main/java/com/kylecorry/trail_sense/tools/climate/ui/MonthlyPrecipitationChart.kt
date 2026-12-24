package com.kylecorry.trail_sense.tools.climate.ui

import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.DistanceUnits
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.colors.AppColor
import com.kylecorry.trail_sense.shared.views.chart.DottedYAxis
import com.kylecorry.trail_sense.shared.views.chart.MonthChartAxis
import com.kylecorry.trail_sense.shared.views.chart.data.BarChartLayer
import com.kylecorry.trail_sense.shared.views.chart.data.MarkerChartLayer
import java.time.Month
import kotlin.math.max


class MonthlyPrecipitationChart(
    private val chart: Chart,
    private val marker: MarkerChartLayer
) {

    private val formatter = FormatService.getInstance(chart.context)

    private val yAxis = DottedYAxis(chart)

    private val unselectedColor =
        Resources.androidTextColorPrimary(chart.context).withAlpha(70)

    private val bars = BarChartLayer(emptyList(), unselectedColor, unselectedColor, AppColor.Blue.color)

    fun plot(data: Map<Month, Distance>, units: DistanceUnits, selected: Month) {
        val values = data.map {
            Vector2(it.key.value.toFloat(), it.value.convertTo(units).value)
        }
        val minimumTop = Distance.from(1f, DistanceUnits.Inches).convertTo(units).value
        yAxis.configureFromZero(max(values.maxOfOrNull { it.y } ?: 0f, minimumTop)) {
            formatter.formatDistance(Distance.from(it, units), 1, false)
        }
        MonthChartAxis.configure(chart)

        bars.data = values
        bars.selected = values.firstOrNull { it.x.toInt() == selected.value }
        marker.data = listOfNotNull(bars.selected)
        chart.plot(yAxis.grid, marker, bars)
    }
}

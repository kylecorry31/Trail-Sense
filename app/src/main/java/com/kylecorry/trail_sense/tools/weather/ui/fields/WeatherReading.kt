package com.kylecorry.trail_sense.tools.weather.ui.fields

import androidx.annotation.DrawableRes
import com.kylecorry.andromeda.views.chart.data.ChartLayer
import com.kylecorry.andromeda.views.chart.label.ChartLabelFormatter
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.units.Reading
import com.kylecorry.trail_sense.shared.views.chart.ChartStat

/**
 * A current reading and its history, shown when its stat card is selected
 */
data class WeatherReading(
    val stat: ChartStat,
    val history: List<Reading<Float>>,
    val chartRange: Range<Float>,
    val axisFormatter: ChartLabelFormatter,
    val format: (Float) -> String,
    val description: String? = null,
    @param:DrawableRes val descriptionIcon: Int? = null,
    val link: WeatherReadingLink? = null,
    val chartBackground: ChartLayer? = null
)

data class WeatherReadingLink(val text: String, val onClick: () -> Unit)

package com.kylecorry.trail_sense.tools.weather.ui.fields

import androidx.annotation.DrawableRes
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.units.Reading
import com.kylecorry.sol.units.TemperatureUnits
import com.kylecorry.trail_sense.shared.views.chart.ChartStat

/**
 * A current reading and its history, shown when its stat card is selected
 * @param temperatureUnits the units of the history if it is a temperature, otherwise null
 */
data class WeatherReading(
    val stat: ChartStat,
    val history: List<Reading<Float>>,
    val chartRange: Range<Float>,
    val formatAxisLabel: (Float) -> String,
    val format: (Float) -> String,
    val description: String? = null,
    @param:DrawableRes val descriptionIcon: Int? = null,
    val link: WeatherReadingLink? = null,
    val temperatureUnits: TemperatureUnits? = null
)

data class WeatherReadingLink(val text: String, val onClick: () -> Unit)

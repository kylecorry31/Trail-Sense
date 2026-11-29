package com.kylecorry.trail_sense.tools.weather.ui.fields

import android.content.Context
import com.kylecorry.sol.units.Temperature
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.tools.weather.domain.TemperaturePrediction

class TemperatureWeatherField(
    private val temperature: Temperature?,
    private val typical: TemperaturePrediction?,
    private val onClick: () -> Unit,
    private val onTypicalClick: () -> Unit
) : WeatherField {
    override fun getStat(context: Context): WeatherStat? {
        temperature ?: return null
        val formatter = FormatService.getInstance(context)
        val units = UserPreferences(context).temperatureUnits
        val typicalRange = typical?.let {
            context.getString(
                R.string.typical_temperature_range,
                formatter.formatTemperature(it.low.convertTo(units)),
                formatter.formatTemperature(it.high.convertTo(units))
            )
        }
        return WeatherStat(
            context.getString(R.string.temperature),
            formatter.formatTemperature(temperature.convertTo(units)),
            typicalRange,
            onDescriptionClick = onTypicalClick,
            onClick = onClick
        )
    }
}

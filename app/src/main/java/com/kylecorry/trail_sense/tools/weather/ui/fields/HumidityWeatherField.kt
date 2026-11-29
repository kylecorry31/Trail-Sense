package com.kylecorry.trail_sense.tools.weather.ui.fields

import android.content.Context
import com.kylecorry.andromeda.sense.Sensors
import com.kylecorry.sol.science.meteorology.Meteorology
import com.kylecorry.sol.units.Temperature
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences

class HumidityWeatherField(
    private val humidity: Float?,
    private val temperature: Temperature?,
    private val onClick: () -> Unit
) : WeatherField {
    override fun getStat(context: Context): WeatherStat? {
        humidity ?: return null
        if (!Sensors.hasHygrometer(context)) {
            return null
        }
        val formatter = FormatService.getInstance(context)
        val units = UserPreferences(context).temperatureUnits
        val dewPoint = temperature?.let {
            val dewPoint = Temperature.celsius(Meteorology.getDewPoint(it.celsius().value, humidity))
            context.getString(R.string.dew_point_value, formatter.formatTemperature(dewPoint.convertTo(units)))
        }
        return WeatherStat(
            context.getString(R.string.humidity),
            formatter.formatPercentage(humidity),
            dewPoint,
            onClick = onClick
        )
    }
}

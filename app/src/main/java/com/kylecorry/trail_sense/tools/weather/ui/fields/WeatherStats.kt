package com.kylecorry.trail_sense.tools.weather.ui.fields

import android.content.Context
import com.kylecorry.andromeda.sense.Sensors
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.science.meteorology.Meteorology
import com.kylecorry.sol.science.meteorology.clouds.CloudGenus
import com.kylecorry.sol.units.Reading
import com.kylecorry.sol.units.Temperature
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.tools.clouds.infrastructure.CloudDetailsService
import com.kylecorry.trail_sense.tools.clouds.ui.CloudDetailsModal
import java.time.Duration
import java.time.Instant

fun getCloudStat(context: Context, cloud: Reading<CloudGenus?>?): WeatherStat? {
    cloud ?: return null
    val formatter = FormatService.getInstance(context)
    val age = maxOf(Duration.between(cloud.time, Instant.now()), Duration.ofMinutes(1))
    return WeatherStat(
        context.getString(R.string.clouds),
        CloudDetailsService(context).getCloudName(cloud.value),
        context.getString(R.string.seen_time_ago, formatter.formatDuration(age, short = true))
    ) {
        CloudDetailsModal(context).show(cloud.value)
    }
}

fun getHumidityStat(
    context: Context,
    humidity: Float?,
    temperature: Temperature?,
    onClick: () -> Unit
): WeatherStat? {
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

fun getTemperatureStat(
    context: Context,
    temperature: Temperature?,
    typical: Range<Temperature>?,
    onClick: () -> Unit,
    onTypicalClick: () -> Unit
): WeatherStat? {
    temperature ?: return null
    val formatter = FormatService.getInstance(context)
    val units = UserPreferences(context).temperatureUnits
    val typicalRange = typical?.let {
        context.getString(
            R.string.typical_temperature_range,
            formatter.formatTemperature(it.start.convertTo(units)),
            formatter.formatTemperature(it.end.convertTo(units))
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

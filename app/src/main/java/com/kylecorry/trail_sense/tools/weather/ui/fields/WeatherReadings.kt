package com.kylecorry.trail_sense.tools.weather.ui.fields

import android.content.Context
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.andromeda.sense.Sensors
import com.kylecorry.andromeda.views.chart.data.FullAreaChartLayer
import com.kylecorry.andromeda.views.chart.label.ChartLabelFormatter
import com.kylecorry.andromeda.views.chart.label.NumberChartLabelFormatter
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.science.meteorology.Meteorology
import com.kylecorry.sol.science.meteorology.PressureCharacteristic
import com.kylecorry.sol.science.meteorology.PressureTendency
import com.kylecorry.sol.units.Pressure
import com.kylecorry.sol.units.PressureUnits
import com.kylecorry.sol.units.Reading
import com.kylecorry.sol.units.Temperature
import com.kylecorry.sol.units.TemperatureUnits
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.Units
import com.kylecorry.trail_sense.shared.colors.AppColor
import com.kylecorry.trail_sense.shared.views.chart.ChartStat
import com.kylecorry.trail_sense.tools.weather.domain.WeatherObservation
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast
import com.kylecorry.trail_sense.tools.weather.domain.isHigh
import com.kylecorry.trail_sense.tools.weather.domain.isLow
import com.kylecorry.trail_sense.tools.weather.ui.PressureCharacteristicImageMapper
import com.kylecorry.trail_sense.tools.weather.ui.WeatherFormatService
import com.kylecorry.trail_sense.tools.weather.ui.charts.PressureChart
import com.kylecorry.trail_sense.tools.weather.ui.charts.RoundedChartRange

fun getPressureReading(
    context: Context,
    forecast: WeatherForecast?,
    observations: List<WeatherObservation>,
    units: PressureUnits,
    isSeaLevel: Boolean
): WeatherReading {
    val pressure = forecast?.current?.observation?.pressure
    val tendency = forecast?.current?.pressureTendency
    val history = observations.map { Reading(it.pressure.convertTo(units).value, it.time) }
    val format = { value: Float ->
        FormatService.getInstance(context).formatPressure(Pressure.from(value, units), Units.getDecimalPlaces(units))
    }
    return WeatherReading(
        ChartStat(
            R.id.pressure_card,
            context.getString(if (isSeaLevel) R.string.pref_use_sea_level_pressure_title else R.string.pressure),
            pressure?.let { format(it.convertTo(units).value) } ?: context.getString(R.string.dash)
        ),
        history,
        RoundedChartRange.of(
            history.map { it.value },
            Pressure.hpa(PressureChart.MARGIN).convertTo(units).value,
            Pressure.hpa(PressureChart.MIN_RANGE).convertTo(units).value,
            getPressureRounding(units)
        ),
        NumberChartLabelFormatter(Units.getDecimalPlaces(units) - 1),
        format,
        tendency?.let { formatTendency(context, it, units) },
        tendency?.let { PressureCharacteristicImageMapper().getImageResource(it.characteristic) },
        pressure?.let { getPressureSystemLink(context, it) }
    )
}

fun getTemperatureReading(
    context: Context,
    forecast: WeatherForecast?,
    observations: List<WeatherObservation>,
    units: TemperatureUnits,
    onForecastClick: () -> Unit
): WeatherReading? {
    val temperature = forecast?.current?.observation?.temperature ?: return null
    val history = observations.map { Reading(it.temperature.convertTo(units).value, it.time) }
    val formatter = FormatService.getInstance(context)
    val format = { value: Float -> formatter.formatTemperature(Temperature.from(value, units)) }
    return WeatherReading(
        ChartStat(
            R.id.temperature_card,
            context.getString(R.string.temperature),
            format(temperature.convertTo(units).value)
        ),
        history,
        RoundedChartRange.of(history.map { it.value }, margin = 5f, minimumRange = 10f, rounding = 5f),
        NumberChartLabelFormatter(),
        format,
        forecast.dailyTemperatureRange?.let { WeatherFormatService(context).formatTypicalTemperatures(it) },
        link = WeatherReadingLink(context.getString(R.string.next_24_hours), onForecastClick),
        chartBackground = FullAreaChartLayer(
            Temperature.celsius(0f).convertTo(units).value,
            -100f,
            AppColor.Gray.color.withAlpha(50)
        )
    )
}

fun getHumidityReading(
    context: Context,
    forecast: WeatherForecast?,
    observations: List<WeatherObservation>,
    units: TemperatureUnits
): WeatherReading? {
    val observation = forecast?.current?.observation
    val humidity = observation?.humidity ?: return null
    if (!Sensors.hasHygrometer(context)) {
        return null
    }
    val formatter = FormatService.getInstance(context)
    val dewPoint = Temperature.celsius(Meteorology.getDewPoint(observation.temperature.celsius().value, humidity))
    val format = { value: Float -> formatter.formatPercentage(value) }
    return WeatherReading(
        ChartStat(R.id.humidity_card, context.getString(R.string.humidity), format(humidity)),
        observations.mapNotNull { reading -> reading.humidity?.let { Reading(it, reading.time) } },
        Range(0f, 100f),
        object : ChartLabelFormatter {
            override fun format(value: Float): String = formatter.formatPercentage(value)
        },
        format,
        context.getString(R.string.dew_point_value, formatter.formatTemperature(dewPoint.convertTo(units)))
    )
}

private fun getPressureRounding(units: PressureUnits): Float {
    return when (units) {
        PressureUnits.Inhg, PressureUnits.Psi -> 0.1f
        PressureUnits.MmHg -> 5f
        else -> 10f
    }
}

private fun formatTendency(context: Context, tendency: PressureTendency, units: PressureUnits): String {
    val amount = FormatService.getInstance(context).formatPressure(
        Pressure.hpa(tendency.amount).convertTo(units),
        Units.getDecimalPlaces(units) + 1
    )
    return context.getString(
        R.string.dot_separated_pair,
        formatCharacteristic(context, tendency.characteristic),
        context.getString(R.string.pressure_tendency_format_2, amount)
    )
}

private fun formatCharacteristic(context: Context, characteristic: PressureCharacteristic): String {
    return context.getString(
        when (characteristic) {
            PressureCharacteristic.FallingFast -> R.string.pressure_falling_fast
            PressureCharacteristic.Falling -> R.string.pressure_falling
            PressureCharacteristic.Steady -> R.string.pressure_steady
            PressureCharacteristic.Rising -> R.string.pressure_rising
            PressureCharacteristic.RisingFast -> R.string.pressure_rising_fast
        }
    )
}

private fun getPressureSystemLink(context: Context, pressure: Pressure): WeatherReadingLink? {
    val (nameId, descriptionId) = when {
        pressure.isHigh() -> R.string.high_pressure to R.string.high_pressure_system_description
        pressure.isLow() -> R.string.low_pressure to R.string.low_pressure_system_description
        else -> return null
    }
    val name = context.getString(nameId)
    return WeatherReadingLink(context.getString(R.string.pressure_system_value, name)) {
        Alerts.dialog(context, name, context.getString(descriptionId), cancelText = null)
    }
}

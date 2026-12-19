package com.kylecorry.trail_sense.tools.weather.domain.forecasting

import com.kylecorry.sol.math.Range
import com.kylecorry.sol.units.Temperature
import java.time.Duration
import java.time.Instant

/**
 * @param dailyTemperatureRange the typical low and high for today, or null when it can't be looked up
 * @param periods the periods from [issuedAt] onward, oldest first, or empty when there is too little history to
 * forecast
 */
data class WeatherForecast(
    val issuedAt: Instant,
    val current: CurrentConditions,
    val dailyTemperatureRange: Range<Temperature>?,
    val periods: List<ForecastPeriod>,
    val alerts: List<WeatherAlert>,
    val pressureHistoryUsed: Duration? = null
)

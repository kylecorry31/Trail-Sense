package com.kylecorry.trail_sense.tools.weather.infrastructure.forecasting

import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastPeriod
import java.time.Duration
import java.time.Instant

/**
 * @param issuedAt the time of the last pressure reading, or the time the sky was forecast from without one
 * @param periods the next 3 hours, 3 to 6 hours and 6 to 14 hours
 * @param stormAlertProbability the chance of a storm, or null when it is below the storm sensitivity
 */
internal data class WeatherModelPrediction(
    val issuedAt: Instant,
    val periods: List<ForecastPeriod>,
    val stormAlertProbability: Float?,
    val pressureHistoryUsed: Duration?
)

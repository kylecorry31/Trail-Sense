package com.kylecorry.trail_sense.tools.weather.infrastructure.forecasting

import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastPeriod
import java.time.Instant

/**
 * @param issuedAt the time of the last pressure reading, or the time the sky was forecast from without one
 * @param periods the next 3 hours, 3 to 12 hours and 12 to 24 hours, where the 3 to 12 hour period has no sky
 * @param stormAlertProbability the chance of a storm, or null when it is below the storm sensitivity
 */
internal data class WeatherModelPrediction(
    val issuedAt: Instant,
    val periods: List<ForecastPeriod>,
    val stormAlertProbability: Float?
)

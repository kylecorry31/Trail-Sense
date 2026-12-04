package com.kylecorry.trail_sense.tools.weather.domain.forecasting

import java.time.Instant

data class ForecastPeriod(
    val validFrom: Instant,
    val validTo: Instant,
    val conditions: List<ForecastCondition>
) {
    private val selector = PrimaryWeatherSelector()
    val primaryCondition: ForecastCondition? = selector.getPrimary(conditions)
    val secondaryCondition: ForecastCondition? = selector.getSecondary(conditions)
}

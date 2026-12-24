package com.kylecorry.trail_sense.tools.weather.domain.forecasting

import java.time.Instant

/**
 * @param conditions the sky, and the events which have reached the forecast sensitivity
 * @param precipitation rain or snow with its chance, even when it is too low to be in [conditions]
 */
data class ForecastPeriod(
    val validFrom: Instant,
    val validTo: Instant,
    val conditions: List<ForecastCondition>,
    val precipitation: ForecastCondition
) {
    val primaryCondition: ForecastCondition? =
        PrimaryWeatherSelector().getPrimary(conditions, precipitation.probability)

    /**
     * The sky first, then the rest by chance, always with the [precipitation]
     */
    val details: List<ForecastCondition> = (conditions + precipitation)
        .distinctBy { it.condition }
        .sortedWith(
            compareByDescending<ForecastCondition> { it.condition.isSky }.thenByDescending { it.probability }
        )
}

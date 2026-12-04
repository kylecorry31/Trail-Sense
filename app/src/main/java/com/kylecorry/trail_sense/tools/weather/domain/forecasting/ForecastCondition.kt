package com.kylecorry.trail_sense.tools.weather.domain.forecasting

/**
 * @param probability from 0 to 1, the chance an event happens in the period, or for the sky, the chance of the
 * likeliest cover
 */
data class ForecastCondition(
    val condition: WeatherCondition,
    val probability: Float
) {
    /**
     * Null for the sky, which is the likeliest cover rather than the chance of an event
     */
    val likelihood: ForecastLikelihood? =
        if (condition.isSky) null else ForecastLikelihood.fromProbability(probability)
}

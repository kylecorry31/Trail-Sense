package com.kylecorry.trail_sense.tools.weather.domain


/**
 * @param probability the chance from 0 to 1 that the condition first happens in its arrival window, or null when it
 * isn't from the forecast model
 */
data class ForecastCondition(
    val condition: WeatherCondition,
    val probability: Float?,
    val arrival: RelativeArrivalTime
) {
    /**
     * Null for the sky, which is the likeliest sky cover rather than a chance of an event
     */
    val likelihood: ForecastLikelihood? =
        if (condition.isSky) null else probability?.let { ForecastLikelihood.fromProbability(it) }
}

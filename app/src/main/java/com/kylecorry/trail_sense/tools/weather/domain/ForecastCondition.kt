package com.kylecorry.trail_sense.tools.weather.domain

import com.kylecorry.sol.science.meteorology.WeatherCondition

/**
 * @param probability the chance from 0 to 1 that the condition first happens in its arrival window, or null when it
 * isn't from the forecast model
 * @param relativeProbability the probability divided by the probability the model needs to forecast the condition at
 * medium sensitivity, so 1 is just enough at medium, or null when the model has no threshold for it, such as for the
 * sky
 */
data class ForecastCondition(
    val condition: WeatherCondition,
    val probability: Float? = null,
    val arrival: RelativeArrivalTime? = null,
    val relativeProbability: Float? = null
) {
    /**
     * Null for the sky, which is the likeliest of clear, overcast and neither rather than a chance of an event
     */
    val likelihood: ForecastLikelihood? =
        if (condition in SKY_CONDITIONS) null else probability?.let { ForecastLikelihood.fromProbability(it) }

    private companion object {
        val SKY_CONDITIONS = setOf(WeatherCondition.Clear, WeatherCondition.Overcast)
    }
}

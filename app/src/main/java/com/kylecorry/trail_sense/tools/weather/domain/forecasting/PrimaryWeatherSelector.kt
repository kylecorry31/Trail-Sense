package com.kylecorry.trail_sense.tools.weather.domain.forecasting

import com.kylecorry.sol.science.meteorology.WeatherCondition
import com.kylecorry.trail_sense.tools.weather.domain.ForecastCondition
import com.kylecorry.trail_sense.tools.weather.domain.ForecastLikelihood

internal class PrimaryWeatherSelector {

    fun getWeather(conditions: List<ForecastCondition>): WeatherCondition? {
        return getPrimary(conditions)?.condition
    }

    /**
     * @return the most important event when it is severe, or at least a chance and more likely than the sky after
     * weighting by importance, otherwise the sky, or the most important event when there is no sky
     */
    fun getPrimary(conditions: List<ForecastCondition>): ForecastCondition? {
        val events = rankEvents(conditions)
        val sky = conditions.firstOrNull { it.condition in SKY_CONDITIONS }
        return events.firstOrNull { sky == null || outweighs(it, sky) } ?: sky ?: events.firstOrNull()
    }

    /**
     * @return the most important event when the sky is the primary condition
     */
    fun getSecondary(conditions: List<ForecastCondition>): ForecastCondition? {
        if (getPrimary(conditions)?.condition !in SKY_CONDITIONS) {
            return null
        }
        return rankEvents(conditions).firstOrNull()
    }

    private fun rankEvents(conditions: List<ForecastCondition>): List<ForecastCondition> {
        val hasPrecipitationType = conditions.any { it.condition in PRECIPITATION_TYPES }
        return conditions
            .filter { it.condition in EVENT_IMPORTANCE }
            .filterNot { hasPrecipitationType && it.condition == WeatherCondition.Precipitation }
            .sortedWith(
                compareByDescending<ForecastCondition> { getScore(it) }
                    .thenBy { EVENT_IMPORTANCE.keys.indexOf(it.condition) }
            )
    }

    private fun outweighs(event: ForecastCondition, sky: ForecastCondition): Boolean {
        if (event.condition in SEVERE_CONDITIONS) {
            return true
        }
        val likelihood = event.likelihood ?: return true
        val chance = event.probability ?: return true
        return likelihood >= ForecastLikelihood.Chance &&
                chance * EVENT_IMPORTANCE.getValue(event.condition) >= (sky.probability ?: 0f)
    }

    private fun getScore(event: ForecastCondition): Float {
        return (event.relativeProbability ?: 1f) * EVENT_IMPORTANCE.getValue(event.condition)
    }

    companion object {
        private val EVENT_IMPORTANCE = linkedMapOf(
            WeatherCondition.Thunderstorm to 3f,
            WeatherCondition.Storm to 3f,
            WeatherCondition.Snow to 2f,
            WeatherCondition.Rain to 2f,
            WeatherCondition.Precipitation to 2f,
            WeatherCondition.Wind to 1.5f
        )
        private val SKY_CONDITIONS = setOf(WeatherCondition.Overcast, WeatherCondition.Clear)
        private val SEVERE_CONDITIONS = setOf(WeatherCondition.Thunderstorm, WeatherCondition.Storm)
        private val PRECIPITATION_TYPES = setOf(WeatherCondition.Rain, WeatherCondition.Snow)
    }
}

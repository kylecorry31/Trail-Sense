package com.kylecorry.trail_sense.tools.weather.domain.forecasting

import com.kylecorry.trail_sense.tools.weather.domain.ForecastCondition
import com.kylecorry.trail_sense.tools.weather.domain.ForecastLikelihood
import com.kylecorry.trail_sense.tools.weather.domain.RelativeArrivalTime
import com.kylecorry.trail_sense.tools.weather.domain.WeatherCondition

internal class PrimaryWeatherSelector {

    fun getWeather(conditions: List<ForecastCondition>): WeatherCondition? {
        return getPrimary(conditions)?.condition
    }

    /**
     * @return the first window's thunderstorm, precipitation or wind, in that order, otherwise the earliest sky, or
     * the earliest event when there is no sky
     */
    fun getPrimary(conditions: List<ForecastCondition>): ForecastCondition? {
        val first = getFirstWindow(conditions) ?: return null
        val events = getHeadlineEvents(conditions)
        return events.firstOrNull { it.arrival == first } ?: getSky(conditions) ?: events.firstOrNull()
    }

    /**
     * @return wind in the first window alongside precipitation, otherwise the most important event of a different
     * type than the primary in the earliest later window
     */
    fun getSecondaryEvent(conditions: List<ForecastCondition>): ForecastCondition? {
        val first = getFirstWindow(conditions) ?: return null
        val primary = getPrimary(conditions)
        val events = getHeadlineEvents(conditions).filter { it != primary }
        if (primary?.condition in WET_CONDITIONS) {
            events.firstOrNull { it.condition == WeatherCondition.Wind && it.arrival == first }?.let { return it }
        }
        return events.firstOrNull { it.arrival > first && it.condition != primary?.condition }
    }

    /**
     * @return the secondary event, otherwise the earliest sky when weather is primary, unless precipitation is likely
     */
    fun getSecondaryOrSky(conditions: List<ForecastCondition>): ForecastCondition? {
        getSecondaryEvent(conditions)?.let { return it }
        val primary = getPrimary(conditions) ?: return null
        if (primary.condition.isSky) {
            return null
        }
        val isLikelyWet = primary.condition in WET_CONDITIONS &&
                (primary.likelihood ?: ForecastLikelihood.Expected) >= ForecastLikelihood.Likely
        return if (isLikelyWet) null else getSky(conditions)
    }

    /**
     * @return the conditions other than the primary and the earliest sky, likeliest first, without the generic
     * precipitation when its type is known
     */
    fun getOtherConditions(conditions: List<ForecastCondition>): List<ForecastCondition> {
        val primary = getPrimary(conditions)
        val sky = getSky(conditions)
        return getNamedConditions(conditions)
            .filter { it != primary && it != sky }
            .sortedByDescending { it.probability ?: 1f }
    }

    private fun getHeadlineEvents(conditions: List<ForecastCondition>): List<ForecastCondition> {
        return getNamedConditions(conditions)
            .filter { it.condition in HEADLINE_ORDER }
            .sortedWith(compareBy({ it.arrival }, { HEADLINE_ORDER.indexOf(it.condition) }))
    }

    private fun getNamedConditions(conditions: List<ForecastCondition>): List<ForecastCondition> {
        val hasPrecipitationType = conditions.any { it.condition in PRECIPITATION_TYPES }
        return conditions.filterNot { hasPrecipitationType && it.condition == WeatherCondition.Precipitation }
    }

    private fun getSky(conditions: List<ForecastCondition>): ForecastCondition? {
        return conditions.filter { it.condition.isSky }.minByOrNull { it.arrival }
    }

    private fun getFirstWindow(conditions: List<ForecastCondition>): RelativeArrivalTime? {
        return conditions.minOfOrNull { it.arrival }
    }

    companion object {
        private val HEADLINE_ORDER = listOf(
            WeatherCondition.Thunderstorm,
            WeatherCondition.Snow,
            WeatherCondition.Rain,
            WeatherCondition.Precipitation,
            WeatherCondition.Wind
        )
        private val PRECIPITATION_TYPES = setOf(WeatherCondition.Rain, WeatherCondition.Snow)
        private val WET_CONDITIONS = setOf(
            WeatherCondition.Thunderstorm,
            WeatherCondition.Snow,
            WeatherCondition.Rain,
            WeatherCondition.Precipitation
        )
    }
}

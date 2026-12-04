package com.kylecorry.trail_sense.tools.weather.domain.forecasting

internal class PrimaryWeatherSelector {

    /**
     * @return the thunder, snow, rain or wind, in that order, otherwise the sky
     */
    fun getPrimary(conditions: List<ForecastCondition>): ForecastCondition? {
        return conditions.filter { it.condition in HEADLINE_ORDER }
            .minByOrNull { HEADLINE_ORDER.indexOf(it.condition) } ?: getSky(conditions)
    }

    /**
     * @return wind alongside precipitation, otherwise the sky when an event is primary, unless precipitation is likely
     */
    fun getSecondary(conditions: List<ForecastCondition>): ForecastCondition? {
        val primary = getPrimary(conditions) ?: return null
        if (primary.condition.isSky) {
            return null
        }
        val isWet = primary.condition in WET_CONDITIONS
        if (isWet) {
            conditions.firstOrNull { it.condition == WeatherCondition.Wind }?.let { return it }
        }
        val isLikelyWet = isWet && (primary.likelihood ?: ForecastLikelihood.Expected) >= ForecastLikelihood.Likely
        return if (isLikelyWet) null else getSky(conditions)
    }

    private fun getSky(conditions: List<ForecastCondition>): ForecastCondition? {
        return conditions.firstOrNull { it.condition.isSky }
    }

    companion object {
        private val HEADLINE_ORDER = listOf(
            WeatherCondition.Thunder,
            WeatherCondition.Snow,
            WeatherCondition.Rain,
            WeatherCondition.Wind
        )
        private val WET_CONDITIONS = setOf(
            WeatherCondition.Thunder,
            WeatherCondition.Snow,
            WeatherCondition.Rain
        )
    }
}

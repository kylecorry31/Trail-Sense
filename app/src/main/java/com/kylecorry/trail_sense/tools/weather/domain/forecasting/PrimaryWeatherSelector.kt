package com.kylecorry.trail_sense.tools.weather.domain.forecasting

internal class PrimaryWeatherSelector {

    /**
     * @param conditions the predicted conditions, which have reached the forecast sensitivity
     * @param precipitationChance from 0 to 1
     */
    fun getPrimary(conditions: List<ForecastCondition>, precipitationChance: Float): ForecastCondition? {
        return getLikelyThunder(conditions, precipitationChance)
            ?: conditions.firstOrNull { it.condition in PRECIPITATION }
            ?: getLikelyWind(conditions)
            ?: conditions.firstOrNull { it.condition.isSky }
    }

    private fun getLikelyThunder(
        conditions: List<ForecastCondition>,
        precipitationChance: Float
    ): ForecastCondition? {
        return conditions.firstOrNull {
            it.condition == WeatherCondition.Thunder &&
                    it.probability >= precipitationChance * MINIMUM_THUNDER_SHARE_OF_PRECIPITATION
        }
    }

    private fun getLikelyWind(conditions: List<ForecastCondition>): ForecastCondition? {
        return conditions.firstOrNull {
            it.condition == WeatherCondition.Wind && it.probability >= MINIMUM_WIND_CHANCE
        }
    }

    companion object {
        private val PRECIPITATION = setOf(WeatherCondition.Rain, WeatherCondition.Snow)
        private const val MINIMUM_THUNDER_SHARE_OF_PRECIPITATION = 0.5f
        private const val MINIMUM_WIND_CHANCE = 0.5f
    }
}

package com.kylecorry.trail_sense.tools.weather.domain.forecasting

enum class ForecastLikelihood {
    SlightChance,
    Chance,
    Likely,
    Expected;

    companion object {
        /**
         * @param probability the chance from 0 to 1
         */
        fun fromProbability(probability: Float): ForecastLikelihood {
            return when {
                probability < 0.25f -> SlightChance
                probability < 0.55f -> Chance
                probability < 0.8f -> Likely
                else -> Expected
            }
        }
    }
}

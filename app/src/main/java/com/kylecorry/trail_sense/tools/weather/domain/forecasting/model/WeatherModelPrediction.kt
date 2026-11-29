package com.kylecorry.trail_sense.tools.weather.domain.forecasting.model

import com.kylecorry.trail_sense.tools.weather.domain.ForecastCondition

/**
 * @param conditions the sky in the next 3 hours, thunderstorms in 12 hours, and each event once for each window it is
 * forecast in
 */
internal data class WeatherModelPrediction(
    val conditions: List<ForecastCondition>,
    val laterConditions: List<ForecastCondition>,
    val isPrecipitationSnow: Boolean,
    val isLaterPrecipitationSnow: Boolean,
    val isStormAlert: Boolean
)

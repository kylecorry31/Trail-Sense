package com.kylecorry.trail_sense.tools.weather.domain.forecasting.model

import com.kylecorry.trail_sense.tools.weather.domain.ForecastCondition
import com.kylecorry.trail_sense.tools.weather.domain.RelativeArrivalTime

/**
 * @param conditions the sky in the next 3 hours and in 12 to 24 hours, and each event once for each window it is
 * forecast in
 * @param snowArrivals the windows where precipitation would mostly be snow
 */
internal data class WeatherModelPrediction(
    val conditions: List<ForecastCondition>,
    val snowArrivals: Set<RelativeArrivalTime>,
    val isStormAlert: Boolean
)

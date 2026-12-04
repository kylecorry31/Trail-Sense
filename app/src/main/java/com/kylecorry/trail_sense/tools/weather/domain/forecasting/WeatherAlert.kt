package com.kylecorry.trail_sense.tools.weather.domain.forecasting

import java.time.Instant

data class WeatherAlert(
    val type: WeatherAlertType,
    val validFrom: Instant,
    val validTo: Instant,
    val probability: Float? = null,
)

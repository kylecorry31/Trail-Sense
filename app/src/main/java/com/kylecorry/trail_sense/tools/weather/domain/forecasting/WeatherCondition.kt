package com.kylecorry.trail_sense.tools.weather.domain.forecasting

enum class WeatherCondition(val isSky: Boolean = false) {
    Rain,
    Snow,
    Thunder,
    Wind,
    Cloudy(true),
    PartlyCloudy(true),
    MostlyClear(true),
    Clear(true)
}

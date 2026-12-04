package com.kylecorry.trail_sense.tools.weather.domain.forecasting

enum class WeatherCondition(val isSky: Boolean = false) {
    Rain,
    Snow,
    Thunder,
    Wind,
    Overcast(true),
    MostlyCloudy(true),
    PartlyCloudy(true),
    Clear(true)
}

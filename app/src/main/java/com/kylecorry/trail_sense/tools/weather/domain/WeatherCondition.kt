package com.kylecorry.trail_sense.tools.weather.domain

enum class WeatherCondition(val isSky: Boolean = false) {
    Clear(true),
    PartlyCloudy(true),
    MostlyCloudy(true),
    Overcast(true),
    Precipitation,
    Rain,
    Snow,
    Storm,
    Wind,
    Thunderstorm
}

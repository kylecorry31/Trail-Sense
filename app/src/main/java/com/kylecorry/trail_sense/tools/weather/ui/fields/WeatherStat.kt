package com.kylecorry.trail_sense.tools.weather.ui.fields

data class WeatherStat(
    val title: String,
    val value: String,
    val description: String? = null,
    val onDescriptionClick: (() -> Unit)? = null,
    val onClick: (() -> Unit)? = null
)

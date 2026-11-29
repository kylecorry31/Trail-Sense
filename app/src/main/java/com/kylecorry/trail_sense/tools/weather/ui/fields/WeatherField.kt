package com.kylecorry.trail_sense.tools.weather.ui.fields

import android.content.Context

interface WeatherField {

    fun getStat(context: Context): WeatherStat?

}

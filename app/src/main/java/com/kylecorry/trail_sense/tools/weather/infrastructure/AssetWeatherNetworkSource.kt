package com.kylecorry.trail_sense.tools.weather.infrastructure

import android.content.Context
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.model.WeatherNetworkSource
import java.io.InputStream

internal class AssetWeatherNetworkSource(private val context: Context) : WeatherNetworkSource {
    override fun open(name: String): InputStream {
        return context.assets.open("weather/$name.bin")
    }
}

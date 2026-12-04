package com.kylecorry.trail_sense.tools.weather.infrastructure.forecasting

import java.io.InputStream

internal fun interface WeatherNetworkSource {
    /**
     * @param name the network, such as "precipitation", without a folder or extension
     */
    fun open(name: String): InputStream
}

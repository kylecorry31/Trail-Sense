package com.kylecorry.trail_sense.tools.weather.domain.forecasting

import com.kylecorry.sol.science.meteorology.PressureTendency
import com.kylecorry.sol.science.meteorology.clouds.CloudGenus
import com.kylecorry.sol.units.Reading
import com.kylecorry.trail_sense.tools.weather.domain.WeatherObservation

/**
 * @param observation the latest weather reading, or null when there are none
 * @param cloud the latest cloud logged in the past 4 hours, where a null genus is a clear sky
 */
data class CurrentConditions(
    val observation: WeatherObservation?,
    val pressureTendency: PressureTendency,
    val cloud: Reading<CloudGenus?>?
)

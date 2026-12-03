package com.kylecorry.trail_sense.tools.weather.domain

import com.kylecorry.sol.science.meteorology.PressureTendency
import com.kylecorry.sol.science.meteorology.clouds.CloudGenus
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Pressure
import com.kylecorry.sol.units.Reading
import com.kylecorry.sol.units.Temperature
import com.kylecorry.trail_sense.shared.data.Identifiable
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.PrimaryWeatherSelector
import java.time.Duration
import java.time.Instant

data class CurrentWeather(
    val prediction: WeatherPrediction,
    val pressureTendency: PressureTendency,
    val observation: WeatherObservation?,
    val clouds: Reading<CloudGenus?>?
)

enum class RelativeArrivalTime {
    Soon,
    Later,
    Distant;

    companion object {
        val SOON_WINDOW: Duration = Duration.ofHours(3)
        val LATER_WINDOW: Duration = Duration.ofHours(12)
        val DISTANT_WINDOW: Duration = Duration.ofHours(24)
    }
}

data class TemperaturePrediction(
    val average: Temperature,
    val low: Temperature,
    val high: Temperature,
    val current: Temperature
)

/**
 * @param conditions the sky in the next 3 hours and in 12 to 24 hours, and each event once for each window it is
 * forecast in
 */
data class WeatherPrediction(
    val conditions: List<ForecastCondition>,
    val temperature: TemperaturePrediction?,
    val alerts: List<WeatherAlert>
) {

    private val primarySelector = PrimaryWeatherSelector()

    val primaryForecast = primarySelector.getPrimary(conditions)
    val primary = primaryForecast?.condition

    val secondaryForecast = primarySelector.getSecondaryEvent(conditions)

    val secondaryCondition = primarySelector.getSecondaryOrSky(conditions)

    val otherConditions = primarySelector.getOtherConditions(conditions)
}

data class WeatherObservation(
    override val id: Long,
    val time: Instant,
    val pressure: Pressure,
    val temperature: Temperature,
    val humidity: Float?,
    val location: Coordinate
) : Identifiable {
    fun pressureReading(): Reading<Pressure> {
        return Reading(pressure, time)
    }
}

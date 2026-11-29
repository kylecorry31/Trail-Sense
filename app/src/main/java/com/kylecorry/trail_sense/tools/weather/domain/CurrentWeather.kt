package com.kylecorry.trail_sense.tools.weather.domain

import com.kylecorry.sol.science.meteorology.PressureTendency
import com.kylecorry.sol.science.meteorology.WeatherCondition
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
    Later;

    companion object {
        val SOON_WINDOW: Duration = Duration.ofHours(3)
        val LATER_WINDOW: Duration = Duration.ofHours(12)
    }
}

data class TemperaturePrediction(
    val average: Temperature,
    val low: Temperature,
    val high: Temperature,
    val current: Temperature
)

/**
 * @param hourly the sky in the next 3 hours, thunderstorms in 12 hours, and each event once for each window it is
 * forecast in
 */
data class WeatherPrediction(
    val hourly: List<ForecastCondition>,
    val daily: List<ForecastCondition>,
    val hourlyArrival: RelativeArrivalTime?,
    val temperature: TemperaturePrediction?,
    val alerts: List<WeatherAlert>
) {

    private val primarySelector = PrimaryWeatherSelector()

    val primaryHourlyForecast = primarySelector.getPrimary(hourly)
    val primaryDailyForecast = primarySelector.getPrimary(daily)
    val primaryHourly = primaryHourlyForecast?.condition
    val primaryDaily = primaryDailyForecast?.condition

    /**
     * The most important event in the next 12 hours when it isn't likely enough to be [primaryHourly]
     */
    val secondaryHourlyForecast = primarySelector.getSecondary(hourly)

    val otherHourlyEvents = primarySelector.getOtherEvents(hourly)

    /**
     * The sky in the next 3 hours, or null when it's the primary condition or not predicted
     */
    val hourlySky = hourly.firstOrNull { it.condition in SKY_CONDITIONS && it != primaryHourlyForecast }

    /**
     * The condition to show beside the primary: the most important event when the sky is primary, otherwise the sky
     */
    val secondaryHourlyCondition = secondaryHourlyForecast ?: hourlySky

    private val hasDailyPrecipitationType = daily.any { it.condition in PRECIPITATION_TYPES }

    /**
     * The 12 to 24 hour conditions, likeliest first, without the generic precipitation when its type is known
     */
    val dailyConditions = daily
        .filterNot { it.condition == WeatherCondition.Precipitation && hasDailyPrecipitationType }
        .sortedByDescending { it.probability ?: 1f }

    private companion object {
        val SKY_CONDITIONS = setOf(WeatherCondition.Clear, WeatherCondition.Overcast)
        val PRECIPITATION_TYPES = setOf(WeatherCondition.Rain, WeatherCondition.Snow)
    }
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

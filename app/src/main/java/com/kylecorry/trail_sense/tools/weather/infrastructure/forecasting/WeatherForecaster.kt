package com.kylecorry.trail_sense.tools.weather.infrastructure.forecasting

import com.kylecorry.sol.math.Range
import com.kylecorry.sol.science.meteorology.clouds.CloudGenus
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Pressure
import com.kylecorry.sol.units.Reading
import com.kylecorry.sol.units.Temperature
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.logging.Logger
import com.kylecorry.trail_sense.tools.weather.domain.WeatherObservation
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.CurrentConditions
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastPressures
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.LocalClimate
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.PressureTendencyCalculator
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.alerts.WeatherAlertGenerator
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.temperatures.ITemperatureService
import com.kylecorry.trail_sense.tools.weather.domain.getLastCloud
import com.kylecorry.trail_sense.tools.weather.infrastructure.IWeatherPreferences
import kotlinx.coroutines.CancellationException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime

internal class WeatherForecaster(
    private val temperatureService: ITemperatureService,
    prefs: IWeatherPreferences,
    private val networks: WeatherNetworkSource,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val climate: LocalClimate? = null
) {

    private val forecastSensitivity = prefs.forecastSensitivity
    private val stormSensitivity = prefs.stormSensitivity
    private val updateFrequency = prefs.weatherUpdateFrequency
    private val alertGenerator = WeatherAlertGenerator()

    /**
     * @param observations sea level readings, oldest first
     */
    suspend fun forecast(
        observations: List<WeatherObservation>,
        clouds: List<Reading<CloudGenus?>>,
        location: Coordinate
    ): WeatherForecast {
        val now = ZonedDateTime.now(clock)
        val pressures = ForecastPressures.getPressures(observations)
        val current = CurrentConditions(
            observations.lastOrNull(),
            PressureTendencyCalculator.getTendency(pressures),
            clouds.getLastCloud(CLOUD_AGE, now.toInstant())
        )
        val prediction = getPrediction(pressures, clouds, location, now.toInstant())
        val temperatureRange = getTemperatureRange(now.toLocalDate())
        val issuedAt = prediction?.issuedAt ?: now.toInstant()
        return WeatherForecast(
            issuedAt,
            current,
            temperatureRange,
            prediction?.periods.orEmpty(),
            alertGenerator.getAlerts(now, issuedAt, temperatureRange, prediction?.stormAlertProbability),
            prediction?.pressureHistoryUsed
        )
    }

    /**
     * @return null without a climate, or without a recent enough pressure history or logged sky
     */
    private fun getPrediction(
        pressures: List<Reading<Pressure>>,
        clouds: List<Reading<CloudGenus?>>,
        location: Coordinate,
        now: Instant
    ): WeatherModelPrediction? {
        climate ?: return null
        val recentPressures = ForecastPressures.takeIfLastIsRecent(pressures, updateFrequency, now)
        return WeatherModel(climate, location, networks, forecastSensitivity, stormSensitivity)
            .predict(recentPressures, LoggedSky.fromLoggedClouds(clouds, now), now)
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun getTemperatureRange(date: LocalDate): Range<Temperature>? {
        return try {
            temperatureService.getTemperatureRange(date).also { isLookupFailing = false }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isLookupFailing) {
                isLookupFailing = true
                getAppService<Logger>().warn(TAG, "Unable to lookup temperature", e)
            }
            null
        }
    }

    companion object {
        private const val TAG = "WeatherForecaster"
        private val CLOUD_AGE = Duration.ofHours(4)

        // WHY: Lookups repeat on every weather calculation, so only the first failure is logged until one succeeds
        @Volatile
        private var isLookupFailing = false
    }
}

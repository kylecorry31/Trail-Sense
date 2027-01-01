package com.kylecorry.trail_sense.tools.weather.infrastructure.forecasting

import com.kylecorry.lynx.anyBoolean
import com.kylecorry.lynx.anyElement
import com.kylecorry.lynx.anyFloat
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyLong
import com.kylecorry.lynx.anyOrNull
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.anyWeighted
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.science.meteorology.clouds.CloudGenus
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.DistanceUnits
import com.kylecorry.sol.units.Pressure
import com.kylecorry.sol.units.Reading
import com.kylecorry.sol.units.Temperature
import com.kylecorry.trail_sense.test_utils.anyCoordinate
import com.kylecorry.trail_sense.tools.weather.domain.ForecastSensitivity
import com.kylecorry.trail_sense.tools.weather.domain.WeatherObservation
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.LocalClimate
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.temperatures.ITemperatureService
import com.kylecorry.trail_sense.tools.weather.infrastructure.IWeatherPreferences
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.Month
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

/**
 * The weather forecast and storm alert, made from the barometer history.
 * Generated: up to 40 pressure readings from the last 3 days, with bursts, long gaps, repeated times
 * and jumps of hundreds of hPa; up to 5 logged clouds; any location and sensitivity settings.
 */
class WeatherForecasterPropertyTest {

    private val now = Instant.parse("2026-12-03T16:00:00Z")

    private data class ForecastInput(
        val observations: List<WeatherObservation>,
        val clouds: List<Reading<CloudGenus?>>,
        val location: Coordinate,
        val forecastSensitivity: ForecastSensitivity,
        val stormSensitivity: ForecastSensitivity
    )

    // Quarter-hour intervals make repeated times common. Other readings can be up to three days old.
    private fun anyReadingTime() = anyValue {
        val ageMinutes = if (anyBoolean().value) {
            anyInt(0, 12).value * 15L
        } else {
            anyLong(0L, Duration.ofDays(3).toMinutes()).value
        }
        now.minus(Duration.ofMinutes(ageMinutes))
    }

    // Most readings are ordinary. A bad sensor or a fast elevator can produce large jumps.
    private fun anyPressureHpa() = anyWeighted(
        1 to anyFloat(300f, 1100f),
        7 to anyFloat(980f, 1040f)
    )

    private fun anyObservations(location: Coordinate) = anyValue {
        List(anyInt(0, 40).value) { index ->
            val pressure = anyPressureHpa().value
            WeatherObservation(
                id = index.toLong(),
                time = anyReadingTime().value,
                pressure = Pressure.hpa(pressure),
                temperature = Temperature.celsius(anyFloat(-60f, 60f).value),
                humidity = anyOrNull(anyFloat(0f, 100f)).value,
                location = location
            )
        }.sortedBy { it.time }
    }

    private fun anyCloudHistory() = anyValue {
        List(anyInt(0, 5).value) {
            val cloud = anyOrNull(anyElement(CloudGenus.entries)).value
            Reading(cloud, anyReadingTime().value)
        }.sortedBy { it.time }
    }

    private fun anyForecastInput() = anyValue {
        val location = anyCoordinate().value
        ForecastInput(
            observations = anyObservations(location).value,
            clouds = anyCloudHistory().value,
            location = location,
            forecastSensitivity = anyElement(ForecastSensitivity.entries).value,
            stormSensitivity = anyElement(ForecastSensitivity.entries).value
        )
    }

    private val temperatures = mock<ITemperatureService>(stubOnly = true) {
        on { getTemperatureRange(any()) } doReturn
                Range(Temperature.celsius(10f), Temperature.celsius(20f))
    }

    // One for each combination of sensitivities
    private val preferencesBySensitivity = mutableMapOf<Pair<ForecastSensitivity, ForecastSensitivity>, IWeatherPreferences>()

    private fun preferences(forecast: ForecastSensitivity, storm: ForecastSensitivity): IWeatherPreferences {
        return preferencesBySensitivity.getOrPut(forecast to storm) {
            mock<IWeatherPreferences>(stubOnly = true) {
                on { forecastSensitivity } doReturn forecast
                on { stormSensitivity } doReturn storm
                on { weatherUpdateFrequency } doReturn Duration.ofMinutes(30)
            }
        }
    }

    private fun forecast(case: ForecastInput): WeatherForecast = runBlocking {
        val preferences = preferences(case.forecastSensitivity, case.stormSensitivity)
        val climate = LocalClimate(
            Month.entries.associateWith { Distance.from(80f, DistanceUnits.Millimeters) },
            Range(Temperature.celsius(10f), Temperature.celsius(20f)),
            Vector2(2f, 0.5f),
            0.6f
        )
        val clock = Clock.fixed(now, ZoneOffset.UTC)
        WeatherForecaster(temperatures, preferences, testWeatherNetworks, clock, climate)
            .forecast(case.observations, case.clouds, case.location)
    }

    private fun checkForecasts(isValid: (WeatherForecast) -> Boolean) {
        checkThat(anyForecastInput()).satisfies { isValid(forecast(it)) }
    }

    @Test
    fun `every chance in the forecast is between zero and one`() {
        checkForecasts { forecast ->
            forecast.periods.all { period ->
                val predictions = period.conditions + period.precipitation
                predictions.all { it.probability in 0f..1f }
            }
        }
    }

    @Test
    fun `the pressure tendency is a real number`() {
        checkForecasts { it.current.pressureTendency.amount.isFinite() }
    }

    @Test
    fun `every forecast period ends after it starts`() {
        checkForecasts { forecast -> forecast.periods.all { it.validTo > it.validFrom } }
    }

    @Test
    fun `a forecast is not issued in the future`() {
        checkForecasts { it.issuedAt <= now }
    }
}

package com.kylecorry.trail_sense.tools.weather.infrastructure.forecasting

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseFloat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.edgeCaseLong
import com.kylecorry.lynx.everySample
import com.kylecorry.lynx.orNull
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.science.meteorology.clouds.CloudGenus
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.DistanceUnits
import com.kylecorry.sol.units.Pressure
import com.kylecorry.sol.units.Reading
import com.kylecorry.sol.units.Temperature
import com.kylecorry.trail_sense.test_utils.coordinate
import com.kylecorry.trail_sense.tools.weather.domain.ForecastSensitivity
import com.kylecorry.trail_sense.tools.weather.domain.WeatherObservation
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.LocalClimate
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.temperatures.ITemperatureService
import com.kylecorry.trail_sense.tools.weather.infrastructure.IWeatherPreferences
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.Month
import java.time.ZoneOffset
import kotlin.random.Random

/**
 * The weather forecast and storm alert, made from the barometer history.
 * Generated: up to 40 pressure readings from the last 3 days, with bursts, long gaps, repeated times
 * and jumps of hundreds of hPa; up to 5 logged clouds; any location and sensitivity settings.
 */
class WeatherForecasterPropertyTest {

    private val now = Instant.parse("2026-12-03T16:00:00Z")

    private data class Case(
        val observations: List<WeatherObservation>,
        val clouds: List<Reading<CloudGenus?>>,
        val location: Coordinate,
        val forecastSensitivity: ForecastSensitivity,
        val stormSensitivity: ForecastSensitivity
    )

    // Minutes before now, often exactly now or the same as another reading
    private fun Random.age(): Duration {
        val minutes = if (nextBoolean()) edgeCaseInt(0..12) * 15L else edgeCaseLong(0L..3 * 24 * 60L)
        return Duration.ofMinutes(minutes)
    }

    private fun Random.case(): Case {
        val location = coordinate()
        val observations = List(edgeCaseInt(0..40)) {
            // Mostly ordinary pressures, sometimes a wild reading from a bad sensor or a fast elevator
            val pressure = if (nextInt(8) == 0) edgeCaseFloat(300f, 1100f) else edgeCaseFloat(980f, 1040f)
            WeatherObservation(
                it.toLong(),
                now.minus(age()),
                Pressure.hpa(pressure),
                Temperature.celsius(edgeCaseFloat(-60f, 60f)),
                orNull { edgeCaseFloat(0f, 100f) },
                location
            )
        }.sortedBy { it.time }
        val clouds = List(edgeCaseInt(0..5)) {
            Reading(orNull { CloudGenus.entries.random(this) }, now.minus(age()))
        }.sortedBy { it.time }
        return Case(
            observations,
            clouds,
            location,
            ForecastSensitivity.entries.random(this),
            ForecastSensitivity.entries.random(this)
        )
    }

    private val temperatures = mock<ITemperatureService>(stubOnly = true) {
        onBlocking { getTemperatureRange(any()) } doReturn
                Range(Temperature.celsius(10f), Temperature.celsius(20f))
    }

    // One for each combination of sensitivities
    private val preferences = mutableMapOf<Pair<ForecastSensitivity, ForecastSensitivity>, IWeatherPreferences>()

    private fun preferences(forecast: ForecastSensitivity, storm: ForecastSensitivity): IWeatherPreferences {
        return preferences.getOrPut(forecast to storm) {
            mock<IWeatherPreferences>(stubOnly = true) {
                on { forecastSensitivity } doReturn forecast
                on { stormSensitivity } doReturn storm
                on { weatherUpdateFrequency } doReturn Duration.ofMinutes(30)
            }
        }
    }

    private fun forecast(case: Case): WeatherForecast = runBlocking {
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
        checkThat(everySample { case() }).satisfies { isValid(forecast(it)) }
    }

    @Test
    fun `every chance in the forecast is between zero and one`() {
        checkForecasts { forecast ->
            forecast.periods.all { period ->
                (period.conditions + period.precipitation).all { it.probability in 0f..1f }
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

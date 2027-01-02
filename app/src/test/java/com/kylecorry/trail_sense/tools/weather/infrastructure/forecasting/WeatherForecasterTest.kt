package com.kylecorry.trail_sense.tools.weather.infrastructure.forecasting

import com.kylecorry.sol.math.Range
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.science.meteorology.Meteorology
import com.kylecorry.sol.science.meteorology.PressureCharacteristic
import com.kylecorry.sol.science.meteorology.clouds.CloudGenus
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.DistanceUnits
import com.kylecorry.sol.units.Pressure
import com.kylecorry.sol.units.Reading
import com.kylecorry.sol.units.Temperature
import com.kylecorry.trail_sense.tools.weather.domain.ForecastSensitivity
import com.kylecorry.trail_sense.tools.weather.domain.WeatherObservation
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastCondition
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.LocalClimate
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherAlertType
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherCondition
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.temperatures.ITemperatureService
import com.kylecorry.trail_sense.tools.weather.infrastructure.IWeatherPreferences
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.Month
import java.time.ZoneOffset

internal class WeatherForecasterTest {

    private lateinit var temperatureService: ITemperatureService
    private lateinit var prefs: IWeatherPreferences

    @BeforeEach
    fun setup() = runBlocking {
        temperatureService = mock()
        prefs = mock()
        whenever(prefs.forecastSensitivity).thenReturn(ForecastSensitivity.Medium)
        whenever(prefs.stormSensitivity).thenReturn(ForecastSensitivity.Medium)
        whenever(prefs.weatherUpdateFrequency).thenReturn(Duration.ofMinutes(30))

        setTemperatures(10f, 20f)
    }

    @Test
    fun `returns the most recent observation`() = runBlocking {
        val observations = fallingPressure(Duration.ofHours(3), 1015f, 1013f)

        val weather = forecaster().forecast(observations, emptyList(), polarLocation)

        assertEquals(observations.last(), weather.current.observation)
    }

    @Test
    fun `has no observation when there are no readings`() = runBlocking {
        val weather = forecaster().forecast(emptyList(), emptyList(), polarLocation)

        assertNull(weather.current.observation)
    }

    @Test
    fun `returns the most recent cloud observation within four hours`() = runBlocking {
        val cloud = Reading<CloudGenus?>(CloudGenus.Cumulus, now.minus(Duration.ofHours(3)))

        val weather = forecaster().forecast(emptyList(), listOf(cloud), polarLocation)

        assertEquals(cloud, weather.current.cloud)
    }

    @Test
    fun `ignores cloud observations older than four hours`() = runBlocking {
        val cloud = Reading<CloudGenus?>(CloudGenus.Cumulus, now.minus(Duration.ofHours(5)))

        val weather = forecaster().forecast(emptyList(), listOf(cloud), polarLocation)

        assertNull(weather.current.cloud)
    }

    @Test
    fun `reports the three hour pressure tendency`() = runBlocking {
        val observations = fallingPressure(Duration.ofHours(3), 1015f, 1012f)

        val weather = forecaster().forecast(observations, emptyList(), polarLocation)

        assertEquals(PressureCharacteristic.Falling, weather.current.pressureTendency.characteristic)
        // 3 hPa lost over 3 hours
        assertEquals(-3f, weather.current.pressureTendency.amount, 0.5f)
    }

    @Test
    fun `reports a rising pressure tendency`() = runBlocking {
        val observations = fallingPressure(Duration.ofHours(3), 1012f, 1015f)

        val weather = forecaster().forecast(observations, emptyList(), polarLocation)

        assertEquals(PressureCharacteristic.Rising, weather.current.pressureTendency.characteristic)
        assertEquals(3f, weather.current.pressureTendency.amount, 0.5f)
    }

    @Test
    fun `removes the daily pressure tide from the tendency`() = runBlocking {
        val equator = Coordinate(0.0, 0.0)
        val observations = fallingPressure(Duration.ofHours(3), 1013f, 1013f, equator)

        val weather = forecaster().forecast(observations, emptyList(), equator)

        val tideChange = Meteorology.getPressureTide(observations.last().time, equator).hpa().value -
            Meteorology.getPressureTide(observations.first().time, equator).hpa().value
        assertEquals(-tideChange, weather.current.pressureTendency.amount, 0.01f)
    }

    @Test
    fun `ignores pressure readings that span less than ten minutes`() = runBlocking {
        // The same drop over 5 minutes is not enough history to be trusted
        val observations = fallingPressure(Duration.ofMinutes(5), 1015f, 1009f)

        val weather = forecaster().forecast(observations, emptyList(), polarLocation)

        assertEquals(PressureCharacteristic.Steady, weather.current.pressureTendency.characteristic)
        assertEquals(0f, weather.current.pressureTendency.amount, 0.001f)
    }

    @Test
    fun `uses pressure readings that span at least ten minutes`() = runBlocking {
        val observations = fallingPressure(Duration.ofMinutes(15), 1015f, 1014.8f)

        val weather = forecaster().forecast(observations, emptyList(), polarLocation)

        assertEquals(PressureCharacteristic.Falling, weather.current.pressureTendency.characteristic)
    }

    @Test
    fun `includes the temperature range from the temperature service`() = runBlocking {
        setTemperatures(low = 4f, high = 24f)

        val weather = forecaster().forecast(emptyList(), emptyList(), polarLocation)

        val temperature = weather.dailyTemperatureRange
        assertNotNull(temperature)
        assertEquals(4f, temperature!!.start.celsius().value, 0.001f)
        assertEquals(24f, temperature.end.celsius().value, 0.001f)
    }

    @Test
    fun `alerts when the day will be cold`() = runBlocking {
        setTemperatures(low = 0f, high = 10f)

        val weather = forecaster().forecast(emptyList(), emptyList(), polarLocation)

        assertTrue(WeatherAlertType.Cold in weather.alertTypes)
        assertFalse(WeatherAlertType.Hot in weather.alertTypes)
    }

    @Test
    fun `alerts when the day will be hot`() = runBlocking {
        setTemperatures(low = 25f, high = 35f)

        val weather = forecaster().forecast(emptyList(), emptyList(), polarLocation)

        assertTrue(WeatherAlertType.Hot in weather.alertTypes)
        assertFalse(WeatherAlertType.Cold in weather.alertTypes)
    }

    @Test
    fun `does not alert for comfortable temperatures`() = runBlocking {
        setTemperatures(low = 10f, high = 20f)

        val weather = forecaster().forecast(emptyList(), emptyList(), polarLocation)

        assertEquals(emptyList<WeatherAlertType>(), weather.alertTypes)
    }

    @Test
    fun `alerts when a storm is predicted`() = runBlocking {
        val observations = fallingPressure(Duration.ofHours(3), 1015f, 985f)

        val weather = forecaster().forecast(observations, emptyList(), polarLocation)

        assertTrue(WeatherAlertType.Storm in weather.alertTypes, weather.alerts.toString())
    }

    @Test
    fun `the forecast is issued at the last reading in three periods`() = runBlocking {
        val observations = fallingPressure(Duration.ofHours(12), 1010f, 995f, temperateLocation)

        val weather = forecaster().forecast(observations, emptyList(), temperateLocation)

        assertEquals(observations.last().time, weather.issuedAt)
        assertEquals(Duration.ofHours(12), weather.pressureHistoryUsed)
        val hours = weather.periods.map {
            Duration.between(weather.issuedAt, it.validFrom).toHours() to
                    Duration.between(weather.issuedAt, it.validTo).toHours()
        }
        assertEquals(listOf(0L to 3L, 3L to 6L, 6L to 14L), hours)
    }

    @Test
    fun `every period has one sky`() = runBlocking {
        val observations = fallingPressure(Duration.ofHours(12), 1010f, 995f, temperateLocation)

        val weather = forecaster().forecast(observations, emptyList(), temperateLocation)

        val skyPeriods = weather.periods.map { period -> period.conditions.count { it.condition.isSky } }
        assertEquals(listOf(1, 1, 1), skyPeriods)
    }

    @Test
    fun `steady high pressure gives a precipitation chance without predicting rain`() = runBlocking {
        val observations = fallingPressure(Duration.ofHours(24), 1030f, 1030f, temperateLocation)

        val weather = forecaster().forecast(observations, emptyList(), temperateLocation)

        assertEquals(3, weather.periods.size)
        assertFalse(WeatherCondition.Rain in weather.hourly)
        for (period in weather.periods) {
            val predicted = period.conditions.map { it.condition }
            assertFalse(period.precipitation.condition in predicted)
            assertTrue(period.precipitation.probability > 0f)
        }
    }

    @Test
    fun `steady high pressure is less cloudy than steady low pressure`() = runBlocking {
        val high = steadySky(1025f)
        val low = steadySky(1000f)

        val highCover = SKIES_BY_COVER.indexOf(high.condition)
        val lowCover = SKIES_BY_COVER.indexOf(low.condition)
        val isLessCloudy = highCover < lowCover ||
                (high.condition == WeatherCondition.Cloudy && low.condition == WeatherCondition.Cloudy &&
                        high.probability < low.probability)
        assertTrue(isLessCloudy, "$high vs $low")
    }

    private suspend fun steadySky(pressure: Float): ForecastCondition {
        val observations = fallingPressure(Duration.ofHours(12), pressure, pressure, temperateLocation)
        val weather = forecaster().forecast(observations, emptyList(), temperateLocation)
        return weather.periods.first().conditions.first { it.condition.isSky }
    }

    @Test
    fun `the forecast predicts precipitation from a fast falling low`() = runBlocking {
        val observations = fallingPressure(Duration.ofHours(12), 1010f, 995f, temperateLocation)

        val weather = forecaster().forecast(observations, emptyList(), temperateLocation)

        assertTrue(WeatherCondition.Rain in weather.hourly)
    }

    @Test
    fun `a more sensitive forecast predicts precipitation from smaller falls`() = runBlocking {
        val falls = ForecastSensitivity.entries.map { sensitivity ->
            whenever(prefs.forecastSensitivity).thenReturn(sensitivity)
            countFallsPredicting(WeatherCondition.Rain, DRY_MONTHLY_PRECIPITATION_MM)
        }

        assertTrue(falls[0] < falls[1] && falls[1] < falls[2], falls.toString())
    }

    @Test
    fun `a more sensitive storm setting alerts from smaller falls`() = runBlocking {
        val falls = ForecastSensitivity.entries.map { sensitivity ->
            whenever(prefs.stormSensitivity).thenReturn(sensitivity)
            countFalls { WeatherAlertType.Storm in it.alertTypes }
        }

        assertTrue(falls[0] < falls[1] && falls[1] < falls[2], falls.toString())
    }

    @Test
    fun `the storm setting does not change the forecast`() = runBlocking {
        val observations = fallingPressure(Duration.ofHours(12), 1015f, 995f, temperateLocation)
        val forecasts = ForecastSensitivity.entries.map { sensitivity ->
            whenever(prefs.stormSensitivity).thenReturn(sensitivity)
            forecaster().forecast(observations, emptyList(), temperateLocation).periods
        }

        assertEquals(1, forecasts.distinct().size, forecasts.toString())
    }

    @Test
    fun `the forecast gives the probability of its conditions`() = runBlocking {
        val observations = fallingPressure(Duration.ofHours(12), 1010f, 995f, temperateLocation)

        val weather = forecaster().forecast(observations, emptyList(), temperateLocation)

        val probabilities = weather.probabilities
        assertTrue(WeatherCondition.Rain in probabilities)
        assertTrue(probabilities.values.all { it in 0f..1f })
    }

    @Test
    fun `the sky has a probability`() = runBlocking {
        val observations = fallingPressure(Duration.ofHours(12), 1010f, 995f, temperateLocation)

        val weather = forecaster().forecast(observations, emptyList(), temperateLocation)

        assertTrue(weather.probabilities.keys.any { it.isSky }, weather.hourly.toString())
    }

    @Test
    fun `the later forecast gives probabilities`() = runBlocking {
        val observations = fallingPressure(Duration.ofHours(12), 1010f, 995f, temperateLocation)

        val weather = forecaster().forecast(observations, emptyList(), temperateLocation)

        val distant = weather.periods.last().conditions
        assertTrue(distant.isNotEmpty())
        assertTrue(distant.all { it.probability in 0f..1f }, distant.toString())
    }

    @Test
    fun `the forecast gives the probability of the sky from a logged cloud`() = runBlocking {
        val observations = fallingPressure(Duration.ofHours(24), 1030f, 1030f, temperateLocation)
        val cloud = Reading<CloudGenus?>(CloudGenus.Stratus, now.minus(Duration.ofMinutes(30)))

        val weather = forecaster().forecast(observations, listOf(cloud), temperateLocation)

        assertTrue(weather.probabilities.keys.any { it in CLOUDY_SKIES }, weather.hourly.toString())
    }

    @Test
    fun `the forecast uses a logged clear sky`() = runBlocking {
        val observations = fallingPressure(Duration.ofHours(12), 1012f, 1010f, temperateLocation)
        val clear = Reading<CloudGenus?>(null, now.minus(Duration.ofMinutes(30)))
        val cloudy = Reading<CloudGenus?>(CloudGenus.Stratus, now.minus(Duration.ofMinutes(30)))

        val clearWeather = forecaster().forecast(observations, listOf(clear), temperateLocation)
        val cloudyWeather = forecaster().forecast(observations, listOf(cloudy), temperateLocation)

        assertTrue(WeatherCondition.Clear in clearWeather.hourly, clearWeather.hourly.toString())
        assertFalse(WeatherCondition.Clear in cloudyWeather.hourly, cloudyWeather.hourly.toString())
    }

    @Test
    fun `the forecast uses a logged cloud for the sky`() = runBlocking {
        val observations = fallingPressure(Duration.ofHours(24), 1030f, 1030f, temperateLocation)
        val cloud = Reading<CloudGenus?>(CloudGenus.Stratus, now.minus(Duration.ofMinutes(30)))

        val weather = forecaster().forecast(observations, listOf(cloud), temperateLocation)

        assertTrue(weather.hourly.any { it in CLOUDY_SKIES }, weather.hourly.toString())
        assertFalse(WeatherCondition.Clear in weather.hourly)
    }

    @Test
    fun `predicts snow in a freezing climate`() = runBlocking {
        val observations = fallingPressure(Duration.ofHours(12), 1010f, 995f, temperateLocation)
        val forecaster = WeatherForecaster(temperatureService, prefs, testWeatherNetworks, clock = clock, climate = climate(80f, low = -15f, high = -5f))

        val weather = forecaster.forecast(observations, emptyList(), temperateLocation)

        assertTrue(WeatherCondition.Snow in weather.hourly, weather.hourly.toString())
        assertFalse(WeatherCondition.Rain in weather.hourly)
    }

    @Test
    fun `a logged cloud forecasts without a pressure history`() = runBlocking {
        val cloud = Reading<CloudGenus?>(CloudGenus.Nimbostratus, now.minus(Duration.ofMinutes(30)))

        val weather = forecaster().forecast(emptyList(), listOf(cloud), temperateLocation)

        assertTrue(WeatherCondition.Rain in weather.hourly, weather.hourly.toString())
        assertTrue(WeatherCondition.Cloudy in weather.hourly, weather.hourly.toString())
    }

    @Test
    fun `a cloud logged hours ago still forecasts without a pressure history`() = runBlocking {
        val cloud = Reading<CloudGenus?>(CloudGenus.Nimbostratus, now.minus(Duration.ofHours(2)))

        val weather = forecaster().forecast(emptyList(), listOf(cloud), temperateLocation)

        assertTrue(weather.hourly.any { it in CLOUDY_SKIES }, weather.hourly.toString())
    }

    @Test
    fun `a cloud logged over four hours ago does not forecast`() = runBlocking {
        val cloud = Reading<CloudGenus?>(CloudGenus.Nimbostratus, now.minus(Duration.ofHours(5)))

        val weather = forecaster().forecast(emptyList(), listOf(cloud), temperateLocation)

        assertEquals(emptyList<WeatherCondition>(), weather.hourly)
    }

    @Test
    fun `without a climate there is no pressure forecast`() = runBlocking {
        val observations = fallingPressure(Duration.ofHours(3), 1015f, 985f)
        val forecaster = WeatherForecaster(temperatureService, prefs, testWeatherNetworks, clock = clock)

        val weather = forecaster.forecast(observations, emptyList(), polarLocation)

        assertEquals(emptyList<WeatherCondition>(), weather.hourly)
        assertEquals(emptyList<WeatherCondition>(), weather.daily)
        assertFalse(WeatherAlertType.Storm in weather.alertTypes)
    }

    @Test
    fun `without a climate there is no cloud forecast`() = runBlocking {
        val cloud = Reading<CloudGenus?>(CloudGenus.Nimbostratus, now.minus(Duration.ofMinutes(30)))
        val forecaster = WeatherForecaster(temperatureService, prefs, testWeatherNetworks, clock = clock)

        val weather = forecaster.forecast(emptyList(), listOf(cloud), temperateLocation)

        assertEquals(emptyList<WeatherCondition>(), weather.hourly)
    }

    @Test
    fun `the forecast ignores pressure readings older than three hours`() = runBlocking {
        val observations = fallingPressure(Duration.ofHours(12), 1010f, 995f, temperateLocation, Duration.ofHours(4))

        val weather = forecaster().forecast(observations, emptyList(), temperateLocation)

        assertEquals(emptyList<WeatherCondition>(), weather.hourly)
        assertEquals(emptyList<WeatherCondition>(), weather.daily)
    }

    @Test
    fun `the forecast uses readings within twice the update frequency`() = runBlocking {
        whenever(prefs.weatherUpdateFrequency).thenReturn(Duration.ofHours(3))
        val observations = fallingPressure(Duration.ofHours(12), 1010f, 995f, temperateLocation, Duration.ofHours(5))

        val weather = forecaster().forecast(observations, emptyList(), temperateLocation)

        assertTrue(WeatherCondition.Rain in weather.hourly, weather.hourly.toString())
    }

    @Test
    fun `cloud only forecast does not credit short or stale pressure history`() = runBlocking {
        val cloud = Reading<CloudGenus?>(CloudGenus.Nimbostratus, now.minus(Duration.ofMinutes(30)))
        val histories = listOf(
            fallingPressure(Duration.ofHours(1), 1010f, 990f, temperateLocation),
            fallingPressure(Duration.ofHours(12), 1010f, 995f, temperateLocation, Duration.ofHours(4))
        )
        for (history in histories) {
            val weather = forecaster().forecast(history, listOf(cloud), temperateLocation)

            assertTrue(weather.periods.isNotEmpty())
            assertNull(weather.pressureHistoryUsed)
        }
    }

    @Test
    fun `the forecast needs two hours of history`() = runBlocking {
        val observations = fallingPressure(Duration.ofHours(1), 1010f, 990f, temperateLocation)

        val weather = forecaster().forecast(observations, emptyList(), temperateLocation)

        assertEquals(emptyList<WeatherCondition>(), weather.hourly)
    }

    private val WeatherForecast.hourly: List<WeatherCondition>
        get() = hourlyForecasts.map { it.condition }

    private val WeatherForecast.daily: List<WeatherCondition>
        get() = periods.drop(2).flatMap { period -> period.conditions.map { it.condition } }

    private val WeatherForecast.hourlyForecasts: List<ForecastCondition>
        get() = periods.take(2).flatMap { it.conditions }

    private val WeatherForecast.probabilities: Map<WeatherCondition, Float>
        get() = hourlyForecasts.associate { it.condition to it.probability }

    private val WeatherForecast.alertTypes: List<WeatherAlertType>
        get() = alerts.map { it.type }

    private fun forecaster(): WeatherForecaster {
        return WeatherForecaster(temperatureService, prefs, testWeatherNetworks, clock = clock, climate = climate(80f))
    }

    // WHY: In a wet climate the most sensitive forecasts predict precipitation from every fall, leaving no room to compare
    private suspend fun countFallsPredicting(
        condition: WeatherCondition,
        monthlyPrecipitationMm: Float = 80f
    ): Int {
        return countFalls(monthlyPrecipitationMm) { condition in it.hourly }
    }

    private suspend fun countFalls(
        monthlyPrecipitationMm: Float = 80f,
        predicate: (WeatherForecast) -> Boolean
    ): Int {
        val forecaster = WeatherForecaster(temperatureService, prefs, testWeatherNetworks, clock = clock, climate = climate(monthlyPrecipitationMm))
        return (0..60).count { step ->
            val observations = fallingPressure(Duration.ofHours(12), 1015f, 1015f - step / 2f, temperateLocation)
            predicate(forecaster.forecast(observations, emptyList(), temperateLocation))
        }
    }

    private fun climate(monthlyPrecipitationMm: Float, low: Float = 10f, high: Float = 20f): LocalClimate {
        return LocalClimate(
            Month.entries.associateWith { Distance.from(monthlyPrecipitationMm, DistanceUnits.Millimeters) },
            Range(Temperature.celsius(low), Temperature.celsius(high)),
            temperatePrevailingWind,
            TEMPERATE_CLOUD_COVER
        )
    }

    private suspend fun setTemperatures(low: Float, high: Float) {
        val range = Range(Temperature.celsius(low), Temperature.celsius(high))
        whenever(temperatureService.getTemperatureRange(any())).thenReturn(range)
    }

    private fun fallingPressure(
        span: Duration,
        from: Float,
        to: Float,
        location: Coordinate = polarLocation,
        age: Duration = Duration.ZERO
    ): List<WeatherObservation> {
        val steps = 10
        return (0..steps).map {
            val percent = it / steps.toFloat()
            WeatherObservation(
                it.toLong(),
                now.minus(age).minus(span).plus(Duration.ofMillis((span.toMillis() * percent).toLong())),
                Pressure.hpa(from + (to - from) * percent),
                Temperature.celsius(15f),
                50f,
                location
            )
        }
    }

    companion object {
        private val CLOUDY_SKIES = setOf(WeatherCondition.PartlyCloudy, WeatherCondition.Cloudy)
        private val SKIES_BY_COVER = listOf(
            WeatherCondition.Clear,
            WeatherCondition.MostlyClear,
            WeatherCondition.PartlyCloudy,
            WeatherCondition.Cloudy
        )
        private val polarLocation = Coordinate(90.0, 0.0)
        private val temperateLocation = Coordinate(42.0, -71.0)
        private val temperatePrevailingWind = Vector2(2f, 0.5f)
        private const val TEMPERATE_CLOUD_COVER = 0.6f
        private const val DRY_MONTHLY_PRECIPITATION_MM = 40f
        private val now = Instant.parse("2026-12-03T16:00:00Z")
        private val clock = Clock.fixed(now, ZoneOffset.UTC)
    }
}

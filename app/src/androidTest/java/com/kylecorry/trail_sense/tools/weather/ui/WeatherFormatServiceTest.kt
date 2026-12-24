package com.kylecorry.trail_sense.tools.weather.ui

import androidx.test.platform.app.InstrumentationRegistry
import com.kylecorry.sol.science.meteorology.PressureCharacteristic
import com.kylecorry.sol.science.meteorology.PressureTendency
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastCondition
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastPeriod
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherAlert
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherAlertType
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherCondition
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.CurrentConditions
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherFormatServiceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val formatter = WeatherFormatService(context)
    private val issuedAt = Instant.parse("2026-12-15T12:00:00Z")

    private fun period(primary: WeatherCondition, precipitation: ForecastCondition) = ForecastPeriod(
        issuedAt,
        issuedAt.plus(Duration.ofHours(3)),
        listOf(ForecastCondition(primary, 0.6f)),
        precipitation
    )

    @Test
    fun forecastHasThePrimaryConditionAndTheRainChance() {
        val period = period(WeatherCondition.Cloudy, ForecastCondition(WeatherCondition.Rain, 0.12f))

        assertEquals("Cloudy • 12% rain", formatter.formatForecast(period))
    }

    @Test
    fun precipitationChanceIsOfSnowWhenSnowIsExpected() {
        val period = period(WeatherCondition.Snow, ForecastCondition(WeatherCondition.Snow, 0.6f))

        assertEquals("60% snow", formatter.formatPrecipitationChance(period))
    }

    @Test
    fun aSmallChanceIsNotShownAsZero() {
        assertEquals("<1%", formatter.formatProbability(0.002f))
        assertEquals("1%", formatter.formatProbability(0.006f))
    }

    @Test
    fun forecastIsNoForecastWithoutAPeriod() {
        assertEquals(context.getString(R.string.weather_no_forecast), formatter.formatForecast(null))
        assertEquals(context.getString(R.string.weather_no_forecast), formatter.formatPrimaryWeather(null))
    }

    @Test
    fun stormAlertHasTheChanceAndTimeRangeOfTheStorm() {
        val forecast = forecast(WeatherAlert(WeatherAlertType.Storm, issuedAt, issuedAt.plus(Duration.ofHours(9)), 0.22f))

        val text = formatter.formatStormAlert(forecast)

        assertTrue(text, text.contains("22%"))
        assertTrue(text, text.contains(context.getString(R.string.now)))
    }

    @Test
    fun stormAlertWithoutAChanceHasTheShortText() {
        val forecast = forecast(WeatherAlert(WeatherAlertType.Storm, issuedAt, issuedAt.plus(Duration.ofHours(9)), null))

        assertEquals(context.getString(R.string.notification_storm_alert_text), formatter.formatStormAlert(forecast))
    }

    private fun forecast(vararg alerts: WeatherAlert) = WeatherForecast(
        issuedAt,
        CurrentConditions(null, PressureTendency(PressureCharacteristic.Steady, 0f), null),
        null,
        emptyList(),
        alerts.toList()
    )
}

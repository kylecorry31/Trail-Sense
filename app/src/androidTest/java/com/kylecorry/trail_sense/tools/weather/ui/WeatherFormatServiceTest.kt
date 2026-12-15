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

    private fun period(vararg conditions: ForecastCondition) =
        ForecastPeriod(issuedAt, issuedAt.plus(Duration.ofHours(3)), conditions.toList())

    @Test
    fun summaryHasTheLikelihoodAndArrivalOfThePrimaryCondition() {
        val period = period(ForecastCondition(WeatherCondition.Rain, 0.8f))
        val rain = period.primaryCondition!!

        val summary = formatter.formatForecastSummary(issuedAt, period)

        assertEquals(formatter.formatForecastCondition(rain, issuedAt, period), summary)
        assertTrue(summary.length > formatter.formatWeather(WeatherCondition.Rain).length)
    }

    @Test
    fun summaryAddsTheSecondaryConditionWhenItIsNotTheSky() {
        val period = period(
            ForecastCondition(WeatherCondition.Rain, 0.8f),
            ForecastCondition(WeatherCondition.Wind, 0.5f)
        )
        val primary = formatter.formatForecastCondition(period.primaryCondition!!, issuedAt, period)
        val secondary = formatter.formatForecastCondition(period.secondaryCondition!!, issuedAt, period)

        val summary = formatter.formatForecastSummary(issuedAt, period)

        assertEquals("$primary, ${secondary.lowercase()}", summary)
    }

    @Test
    fun summaryLeavesOutASkySecondaryCondition() {
        val period = period(
            ForecastCondition(WeatherCondition.Rain, 0.8f),
            ForecastCondition(WeatherCondition.Cloudy, 0.9f)
        )
        val primary = formatter.formatForecastCondition(period.primaryCondition!!, issuedAt, period)

        assertEquals(primary, formatter.formatForecastSummary(issuedAt, period))
    }

    @Test
    fun summaryIsNoChangeForAPeriodWithoutAPrimaryCondition() {
        assertEquals(
            context.getString(R.string.weather_no_change),
            formatter.formatForecastSummary(issuedAt, period())
        )
    }

    @Test
    fun summaryIsNoForecastWithoutAPeriod() {
        assertEquals(
            context.getString(R.string.weather_no_forecast),
            formatter.formatForecastSummary(issuedAt, null)
        )
        assertEquals(
            context.getString(R.string.weather_no_forecast),
            formatter.formatPrimaryWeather(null)
        )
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

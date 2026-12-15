package com.kylecorry.trail_sense.tools.weather.ui

import android.content.Context
import androidx.annotation.DrawableRes
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastCondition
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastLikelihood
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastPeriod
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherAlertType
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherCondition
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

class WeatherFormatService(private val context: Context) {

    private val formatter by lazy { FormatService.getInstance(context) }
    private val prefs by lazy { UserPreferences(context) }

    @DrawableRes
    fun getWeatherImage(condition: WeatherCondition?): Int {
        return when (condition) {
            WeatherCondition.Clear -> R.drawable.sunny
            WeatherCondition.MostlyClear -> R.drawable.partly_cloudy
            WeatherCondition.PartlyCloudy -> R.drawable.mostly_cloudy
            WeatherCondition.Cloudy -> R.drawable.cloudy
            WeatherCondition.Wind -> R.drawable.wind
            WeatherCondition.Rain -> R.drawable.light_rain
            WeatherCondition.Snow -> R.drawable.ic_precipitation_snow
            WeatherCondition.Thunder -> R.drawable.storm
            null -> R.drawable.steady
        }
    }

    fun formatWeather(condition: WeatherCondition?): String {
        return when (condition) {
            WeatherCondition.Clear -> context.getString(R.string.weather_clear)
            WeatherCondition.MostlyClear -> context.getString(R.string.weather_mostly_clear)
            WeatherCondition.PartlyCloudy -> context.getString(R.string.weather_partly_cloudy)
            WeatherCondition.Cloudy -> context.getString(R.string.weather_cloudy)
            WeatherCondition.Wind -> context.getString(R.string.weather_wind)
            WeatherCondition.Rain -> context.getString(R.string.precipitation_rain)
            WeatherCondition.Snow -> context.getString(R.string.precipitation_snow)
            WeatherCondition.Thunder -> context.getString(R.string.weather_thunderstorm)
            null -> context.getString(R.string.weather_no_change)
        }
    }

    fun formatNoForecast(): String {
        return context.getString(R.string.weather_no_forecast)
    }

    /**
     * @param period null when there is no forecast
     */
    fun formatPrimaryWeather(period: ForecastPeriod?): String {
        period ?: return formatNoForecast()
        return formatWeather(period.primaryCondition?.condition)
    }

    fun formatLikelihood(likelihood: ForecastLikelihood?): String {
        return when (likelihood) {
            ForecastLikelihood.SlightChance -> context.getString(R.string.weather_likelihood_slight_chance)
            ForecastLikelihood.Chance -> context.getString(R.string.weather_likelihood_possible)
            ForecastLikelihood.Likely -> context.getString(R.string.weather_likelihood_likely)
            ForecastLikelihood.Expected, null -> ""
        }
    }

    fun formatLikelihoodAndArrival(
        likelihood: ForecastLikelihood?,
        issuedAt: Instant,
        period: ForecastPeriod
    ): String {
        val likelihoodText = formatLikelihood(likelihood)
        val arrivalText = formatWeatherArrival(issuedAt, period)
        return when {
            likelihoodText.isEmpty() -> arrivalText
            arrivalText.isEmpty() -> likelihoodText
            else -> context.getString(R.string.weather_likelihood_arrival, likelihoodText, arrivalText)
        }
    }

    fun formatForecastCondition(forecast: ForecastCondition, issuedAt: Instant, period: ForecastPeriod): String {
        val likelihoodAndArrival = formatLikelihoodAndArrival(forecast.likelihood, issuedAt, period).lowercase()
        return "${formatWeather(forecast.condition)} $likelihoodAndArrival".trim()
    }

    /**
     * @param period null when there is no forecast
     */
    fun formatForecastSummary(issuedAt: Instant, period: ForecastPeriod?): String {
        period ?: return formatNoForecast()
        val primary = period.primaryCondition
        val primaryText = primary?.let { formatForecastCondition(it, issuedAt, period) } ?: formatWeather(null)
        val secondaryText = period.secondaryCondition
            ?.takeUnless { it.condition.isSky }
            ?.let { formatForecastCondition(it, issuedAt, period).lowercase() }
        return listOfNotNull(primaryText, secondaryText).joinToString(", ")
    }

    fun formatWeatherArrival(issuedAt: Instant, period: ForecastPeriod): String {
        val start = Duration.between(issuedAt, period.validFrom).toHours().toInt()
        val end = Duration.between(issuedAt, period.validTo).toHours().toInt()
        return if (start <= 0) {
            context.getString(R.string.weather_within_hours, end)
        } else {
            context.getString(R.string.weather_in_hour_range, start, end)
        }
    }

    fun formatPeriodTime(issuedAt: Instant, period: ForecastPeriod): String {
        return formatTimeRange(issuedAt, period.validFrom, period.validTo)
    }

    fun formatTimeRange(issuedAt: Instant, from: Instant, to: Instant): String {
        val start = if (from <= issuedAt) context.getString(R.string.now) else formatNearestHour(from)
        return context.getString(R.string.weather_time_range, start, formatNearestHour(to))
    }

    private fun formatNearestHour(time: Instant): String {
        val hour = time.toZonedDateTime().plusMinutes(30).truncatedTo(ChronoUnit.HOURS)
        return formatter.formatTime(hour, includeSeconds = false, includeMinutes = prefs.use24HourTime)
    }

    fun formatStormAlert(forecast: WeatherForecast): String {
        val storm = forecast.alerts.firstOrNull { it.type == WeatherAlertType.Storm }
        val probability = storm?.probability ?: return context.getString(R.string.notification_storm_alert_text)
        return context.getString(
            R.string.notification_storm_alert_text_details,
            formatter.formatPercentage(probability * 100),
            formatTimeRange(forecast.issuedAt, storm.validFrom, storm.validTo)
        )
    }

    fun formatAlert(type: WeatherAlertType): String {
        return when (type) {
            WeatherAlertType.Storm -> context.getString(R.string.weather_storm)
            WeatherAlertType.Hot -> context.getString(R.string.hot)
            WeatherAlertType.Cold -> context.getString(R.string.cold)
        }
    }

    fun formatAlertDescription(type: WeatherAlertType): String {
        return when (type) {
            WeatherAlertType.Storm -> context.getString(R.string.weather_alert_storm_description)
            WeatherAlertType.Hot -> context.getString(R.string.weather_alert_hot_description)
            WeatherAlertType.Cold -> context.getString(R.string.weather_alert_cold_description)
        }
    }
}

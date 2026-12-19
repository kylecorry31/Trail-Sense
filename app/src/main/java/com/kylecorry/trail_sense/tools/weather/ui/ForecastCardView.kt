package com.kylecorry.trail_sense.tools.weather.ui

import android.content.Context
import android.content.res.ColorStateList
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import com.kylecorry.andromeda.alerts.Alerts
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastCondition
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastPeriod
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherAlert
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherAlertType
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast
import java.time.Duration
import java.time.Instant

class ForecastCardView(context: Context, attrs: AttributeSet?) : MaterialCardView(context, attrs) {

    private val formatter by lazy { FormatService.getInstance(context) }
    private val weatherFormatter by lazy { WeatherFormatService(context) }
    private val inflater = LayoutInflater.from(context)

    private val icon: ImageView
    private val condition: TextView
    private val arrival: TextView
    private val probability: TextView
    private val secondaryDivider: View
    private val secondary: View
    private val secondaryIcon: ImageView
    private val secondaryCondition: TextView
    private val secondaryProbability: TextView
    private val alerts: LinearLayout
    private val footer: TextView
    private val timeline: ForecastTimelineView

    init {
        inflate(context, R.layout.view_forecast_card, this)
        icon = findViewById(R.id.forecast_icon)
        condition = findViewById(R.id.forecast_condition)
        arrival = findViewById(R.id.forecast_arrival)
        probability = findViewById(R.id.forecast_probability)
        secondaryDivider = findViewById(R.id.forecast_secondary_divider)
        secondary = findViewById(R.id.forecast_secondary)
        secondaryIcon = findViewById(R.id.forecast_secondary_icon)
        secondaryCondition = findViewById(R.id.forecast_secondary_condition)
        secondaryProbability = findViewById(R.id.forecast_secondary_probability)
        alerts = findViewById(R.id.forecast_alerts)
        footer = findViewById(R.id.forecast_footer)
        timeline = findViewById(R.id.forecast_timeline)
    }

    /**
     * @param history the available pressure history, or null when fewer than two readings are available
     * @param lastReading the time of the last pressure reading, or null when there are none
     */
    fun show(forecast: WeatherForecast, history: Duration?, lastReading: Instant?, maxReadingAge: Duration) {
        val first = forecast.periods.getOrNull(0)
        showHeadline(forecast, first, history, lastReading, maxReadingAge)
        showSecondary(first?.secondaryCondition)
        showAlerts(forecast.issuedAt, forecast.alerts)
        timeline.isVisible = forecast.periods.isNotEmpty()
        timeline.show(forecast)
        showFooter(forecast.pressureHistoryUsed, lastReading)
    }

    private fun showHeadline(
        forecast: WeatherForecast,
        period: ForecastPeriod?,
        history: Duration?,
        lastReading: Instant?,
        maxReadingAge: Duration
    ) {
        val primary = period?.primaryCondition
        val isStale = lastReading != null && Duration.between(lastReading, Instant.now()) > maxReadingAge
        icon.setImageResource(weatherFormatter.getWeatherImage(primary?.condition))
        condition.text = weatherFormatter.formatPrimaryWeather(period)
        arrival.text = when {
            primary == null && (history ?: Duration.ZERO) < MINIMUM_HISTORY -> context.getString(
                R.string.weather_not_enough_history,
                formatter.formatDuration(MINIMUM_HISTORY, short = true)
            )

            primary == null && isStale -> context.getString(
                R.string.weather_readings_out_of_date,
                formatter.formatDuration(maxReadingAge, short = true)
            )

            primary == null -> ""

            else -> weatherFormatter.formatPeriodTime(forecast.issuedAt, period)
        }
        arrival.isVisible = arrival.text.isNotEmpty()

        probability.text = primary?.let { formatter.formatPercentage(it.probability * 100) }
        probability.isVisible = primary != null
    }

    private fun showSecondary(forecast: ForecastCondition?) {
        secondary.isVisible = forecast != null
        secondaryDivider.isVisible = forecast != null
        forecast ?: return
        secondaryIcon.setImageResource(weatherFormatter.getWeatherImage(forecast.condition))
        secondaryCondition.text = weatherFormatter.formatWeather(forecast.condition)
        secondaryProbability.text = formatter.formatPercentage(forecast.probability * 100)
    }

    private fun showAlerts(issuedAt: Instant, weatherAlerts: List<WeatherAlert>) {
        alerts.isVisible = weatherAlerts.isNotEmpty()
        alerts.removeAllViews()
        weatherAlerts.forEach {
            val row = inflater.inflate(R.layout.view_weather_alert_row, alerts, false)
            val isSevere = it.type == WeatherAlertType.Storm
            val background = if (isSevere) {
                MaterialColors.getColor(row, com.google.android.material.R.attr.colorErrorContainer)
            } else {
                context.getColor(R.color.weather_caution_container)
            }
            val foreground = if (isSevere) {
                MaterialColors.getColor(row, com.google.android.material.R.attr.colorOnErrorContainer)
            } else {
                context.getColor(R.color.weather_on_caution_container)
            }
            row.backgroundTintList = ColorStateList.valueOf(background)
            row.findViewById<ImageView>(R.id.alert_icon).imageTintList = ColorStateList.valueOf(foreground)
            row.findViewById<ImageView>(R.id.alert_details).imageTintList = ColorStateList.valueOf(foreground)
            val title = row.findViewById<TextView>(R.id.alert_title)
            title.setTextColor(foreground)
            title.text = weatherFormatter.formatAlert(it.type)
            val subtitle = row.findViewById<TextView>(R.id.alert_subtitle)
            subtitle.setTextColor(foreground)
            subtitle.isVisible = isSevere
            subtitle.text = weatherFormatter.formatTimeRange(issuedAt, it.validFrom, it.validTo)
            val probability = row.findViewById<TextView>(R.id.alert_probability)
            probability.setTextColor(foreground)
            probability.isVisible = it.probability != null
            probability.text = it.probability?.let { chance -> formatter.formatPercentage(chance * 100) }
            row.setOnClickListener { _ ->
                Alerts.dialog(
                    context,
                    weatherFormatter.formatAlert(it.type),
                    weatherFormatter.formatAlertDescription(it.type),
                    cancelText = null
                )
            }
            alerts.addView(row)
        }
    }

    private fun showFooter(history: Duration?, lastReading: Instant?) {
        val parts = listOfNotNull(
            history?.let {
                context.getString(R.string.weather_based_on_readings, formatter.formatDuration(it, short = true))
            },
            lastReading?.let {
                val age = maxOf(Duration.between(it, Instant.now()), Duration.ofMinutes(1))
                context.getString(R.string.weather_updated_time_ago, formatter.formatDuration(age, short = true))
            }
        )
        footer.text = parts.joinToString(" ${context.getString(R.string.dot)} ")
        footer.isVisible = parts.isNotEmpty()
    }

    private companion object {
        val MINIMUM_HISTORY: Duration = Duration.ofHours(2)
    }
}

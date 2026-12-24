package com.kylecorry.trail_sense.tools.weather.ui

import android.content.Context
import android.content.res.ColorStateList
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import com.kylecorry.andromeda.alerts.Alerts
import com.google.android.material.color.MaterialColors
import com.kylecorry.andromeda.views.list.ListItem
import com.kylecorry.andromeda.views.list.ResourceListIcon
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.CustomUiUtils
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastPeriod
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherAlert
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherAlertType
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast
import java.time.Duration
import java.time.Instant

class ForecastView(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {

    private val formatter by lazy { FormatService.getInstance(context) }
    private val weatherFormatter by lazy { WeatherFormatService(context) }
    private val inflater = LayoutInflater.from(context)

    private val periods: LinearLayout
    private val empty: TextView
    private val emptyReason: TextView
    private val alerts: LinearLayout

    init {
        orientation = VERTICAL
        inflate(context, R.layout.view_forecast, this)
        periods = findViewById(R.id.forecast_periods)
        empty = findViewById(R.id.forecast_empty)
        emptyReason = findViewById(R.id.forecast_empty_reason)
        alerts = findViewById(R.id.forecast_alerts)
    }

    /**
     * @param history the available pressure history, or null when fewer than two readings are available
     * @param lastReading the time of the last pressure reading, or null when there are none
     */
    fun show(forecast: WeatherForecast, history: Duration?, lastReading: Instant?, maxReadingAge: Duration) {
        showPeriods(forecast)
        showEmptyReason(forecast.periods.isEmpty(), history, lastReading, maxReadingAge)
        showAlerts(forecast)
    }

    private fun showPeriods(forecast: WeatherForecast) {
        periods.removeAllViews()
        forecast.periods.forEach { period ->
            val card = inflater.inflate(R.layout.view_forecast_period_card, periods, false)
            val time = weatherFormatter.formatPeriodTime(forecast.issuedAt, period)
            card.findViewById<TextView>(R.id.forecast_period_time).text = time
            card.findViewById<ImageView>(R.id.forecast_period_icon)
                .setImageResource(weatherFormatter.getWeatherImage(period.primaryCondition?.condition))
            card.findViewById<TextView>(R.id.forecast_period_condition).text =
                weatherFormatter.formatPrimaryWeather(period)
            card.findViewById<TextView>(R.id.forecast_period_chance).text =
                weatherFormatter.formatPrecipitationChance(period)
            card.setOnClickListener { showDetails(time, period) }
            periods.addView(card)
        }
    }

    private fun showDetails(time: String, period: ForecastPeriod) {
        CustomUiUtils.showList(
            context,
            time,
            period.details.mapIndexed { index, forecast ->
                ListItem(
                    index.toLong(),
                    weatherFormatter.formatWeather(forecast.condition),
                    icon = ResourceListIcon(weatherFormatter.getWeatherImage(forecast.condition)),
                    trailingText = weatherFormatter.formatProbability(forecast.probability)
                )
            }
        )
    }

    private fun showEmptyReason(
        isEmpty: Boolean,
        history: Duration?,
        lastReading: Instant?,
        maxReadingAge: Duration
    ) {
        val isStale = lastReading != null && Duration.between(lastReading, Instant.now()) > maxReadingAge
        val reason = when {
            !isEmpty -> null

            (history ?: Duration.ZERO) < MINIMUM_HISTORY -> context.getString(
                R.string.weather_not_enough_history,
                formatter.formatDuration(MINIMUM_HISTORY, short = true)
            )

            isStale -> context.getString(
                R.string.weather_readings_out_of_date,
                formatter.formatDuration(maxReadingAge, short = true)
            )

            else -> null
        }
        empty.isVisible = isEmpty
        emptyReason.text = reason
        emptyReason.isVisible = reason != null
    }

    private fun showAlerts(forecast: WeatherForecast) {
        alerts.isVisible = forecast.alerts.isNotEmpty()
        alerts.removeAllViews()
        val hasStorm = forecast.alerts.any { it.type == WeatherAlertType.Storm }
        forecast.alerts.forEach {
            val row = if (it.type == WeatherAlertType.Storm) {
                createAlertRow(
                    it,
                    R.drawable.ic_alert,
                    weatherFormatter.formatTimeRange(forecast.issuedAt, it.validFrom, it.validTo)
                ).apply { highlight(this) }
            } else {
                createAlertRow(
                    it,
                    R.drawable.thermometer,
                    forecast.dailyTemperatureRange?.let(weatherFormatter::formatTypicalTemperatures)
                )
            }
            if (!hasStorm) {
                row.updatePadding(left = 0, right = 0)
            }
            alerts.addView(row)
        }
    }

    private fun createAlertRow(alert: WeatherAlert, @DrawableRes icon: Int, subtitle: String?): View {
        val row = inflater.inflate(R.layout.view_weather_alert_row, alerts, false)
        row.findViewById<ImageView>(R.id.alert_icon).setImageResource(icon)
        row.findViewById<TextView>(R.id.alert_title).text = weatherFormatter.formatAlert(alert)
        val subtitleView = row.findViewById<TextView>(R.id.alert_subtitle)
        subtitleView.text = subtitle
        subtitleView.isVisible = subtitle != null
        row.setOnClickListener {
            Alerts.dialog(
                context,
                weatherFormatter.formatAlert(alert.type),
                weatherFormatter.formatAlertDescription(alert.type),
                cancelText = null
            )
        }
        return row
    }

    private fun highlight(row: View) {
        val foreground = MaterialColors.getColor(row, com.google.android.material.R.attr.colorOnErrorContainer)
        row.setBackgroundResource(R.drawable.rounded_rectangle)
        row.backgroundTintList = ColorStateList.valueOf(
            MaterialColors.getColor(row, com.google.android.material.R.attr.colorErrorContainer)
        )
        listOf(R.id.alert_icon, R.id.alert_details).forEach {
            row.findViewById<ImageView>(it).imageTintList = ColorStateList.valueOf(foreground)
        }
        listOf(R.id.alert_title, R.id.alert_subtitle).forEach {
            row.findViewById<TextView>(it).setTextColor(foreground)
        }
    }

    private companion object {
        val MINIMUM_HISTORY: Duration = Duration.ofHours(2)
    }
}

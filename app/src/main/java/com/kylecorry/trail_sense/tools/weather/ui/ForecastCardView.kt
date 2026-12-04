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
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastCondition
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastPeriod
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherAlert
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherAlertType
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherCondition
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast
import java.time.Duration
import java.time.Instant

class ForecastCardView(context: Context, attrs: AttributeSet?) : MaterialCardView(context, attrs) {

    private val formatter by lazy { FormatService.getInstance(context) }
    private val weatherFormatter by lazy { WeatherFormatService(context) }
    private val inflater = LayoutInflater.from(context)
    private val preferences by lazy { PreferencesSubsystem.getInstance(context).preferences }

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
    private val soon: View
    private val soonTitle: TextView
    private val soonList: LinearLayout
    private val later: View
    private val laterTitle: TextView
    private val laterList: LinearLayout
    private val expandToggle: View
    private val expandLabel: TextView
    private val expandIcon: ImageView
    private val expanded: View
    private val daily: View
    private val dailyTitle: TextView
    private val dailyList: LinearLayout
    private val footer: TextView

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
        soon = findViewById(R.id.forecast_soon)
        soonList = findViewById(R.id.forecast_soon_list)
        later = findViewById(R.id.forecast_later)
        laterList = findViewById(R.id.forecast_later_list)
        expandToggle = findViewById(R.id.forecast_expand_toggle)
        expandLabel = findViewById(R.id.forecast_expand_label)
        expandIcon = findViewById(R.id.forecast_expand_icon)
        expanded = findViewById(R.id.forecast_expanded)
        daily = findViewById(R.id.forecast_daily)
        dailyList = findViewById(R.id.forecast_daily_list)
        footer = findViewById(R.id.forecast_footer)
        soonTitle = findViewById(R.id.forecast_soon_title)
        laterTitle = findViewById(R.id.forecast_later_title)
        dailyTitle = findViewById(R.id.forecast_daily_title)
        expandToggle.setOnClickListener { updateExpansion(!isExpanded) }
        updateExpansion(isExpanded)
    }

    private var isExpanded: Boolean
        get() = preferences.getBoolean(PREF_EXPANDED) ?: false
        set(value) = preferences.putBoolean(PREF_EXPANDED, value)

    private fun updateExpansion(value: Boolean) {
        isExpanded = value
        expanded.isVisible = value
        expandLabel.setText(if (value) R.string.show_less else R.string.show_more)
        expandIcon.rotation = if (value) 180f else 0f
    }

    /**
     * @param history the span of pressure readings the forecast used, or null when it only used logged clouds
     * @param lastReading the time of the last pressure reading, or null when there are none
     */
    fun show(forecast: WeatherForecast, history: Duration?, lastReading: Instant?, maxReadingAge: Duration) {
        val first = forecast.periods.getOrNull(0)
        showHeadline(forecast, first, history, lastReading, maxReadingAge)
        showSecondary(first?.secondaryCondition)
        showAlerts(forecast.alerts)
        val shown = listOfNotNull(first?.primaryCondition, first?.secondaryCondition)
        val soonConditions = first?.conditions.orEmpty().filter { it !in shown && !it.condition.isSky }
        showPeriod(soon, soonTitle, soonList, forecast, first, soonConditions)
        showPeriod(later, laterTitle, laterList, forecast, forecast.periods.getOrNull(1))
        showPeriod(daily, dailyTitle, dailyList, forecast, forecast.periods.getOrNull(2))
        expandToggle.isVisible = later.isVisible || daily.isVisible
        showFooter(history, lastReading)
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
        condition.text = weatherFormatter.formatWeather(primary?.condition)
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

            else -> weatherFormatter.formatWeatherArrival(forecast.issuedAt, period).replaceFirstChar { it.uppercase() }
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

    private fun showAlerts(weatherAlerts: List<WeatherAlert>) {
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

    private fun showPeriod(
        section: View,
        title: TextView,
        list: LinearLayout,
        forecast: WeatherForecast,
        period: ForecastPeriod?,
        conditions: List<ForecastCondition> = period?.conditions.orEmpty()
    ) {
        section.isVisible = period != null && conditions.isNotEmpty()
        list.removeAllViews()
        period ?: return
        title.text = if (period == forecast.periods.firstOrNull()) {
            weatherFormatter.formatWeatherArrival(forecast.issuedAt, period).replaceFirstChar { it.uppercase() }
        } else {
            weatherFormatter.formatWeatherPeriod(forecast.issuedAt, period)
        }
        conditions.sortedByDescending { it.probability }.forEach {
            val row = inflater.inflate(R.layout.view_weather_condition_row, list, false)
            row.findViewById<ImageView>(R.id.condition_icon).setImageResource(weatherFormatter.getWeatherImage(it.condition))
            row.findViewById<TextView>(R.id.condition_name).text = weatherFormatter.formatWeather(it.condition)
            val chance = row.findViewById<TextView>(R.id.condition_probability)
            chance.text = formatter.formatPercentage(it.probability * 100)
            if (it.condition in SEVERE_CONDITIONS) {
                chance.setTextColor(MaterialColors.getColor(row, androidx.appcompat.R.attr.colorError))
            }
            list.addView(row)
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
        const val PREF_EXPANDED = "pref_weather_forecast_card_expanded"
        val SEVERE_CONDITIONS = setOf(WeatherCondition.Thunder)
    }
}

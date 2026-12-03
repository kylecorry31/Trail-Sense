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
import com.kylecorry.trail_sense.tools.weather.domain.WeatherCondition
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.tools.weather.domain.ForecastCondition
import com.kylecorry.trail_sense.tools.weather.domain.RelativeArrivalTime
import com.kylecorry.trail_sense.tools.weather.domain.WeatherAlert
import com.kylecorry.trail_sense.tools.weather.domain.WeatherPrediction
import java.time.Duration
import java.time.Instant

class ForecastCardView(context: Context, attrs: AttributeSet?) : MaterialCardView(context, attrs) {

    private val formatter by lazy { FormatService.getInstance(context) }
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
    private val secondaryArrival: TextView
    private val alerts: LinearLayout
    private val soon: View
    private val soonList: LinearLayout
    private val later: View
    private val laterList: LinearLayout
    private val expandToggle: View
    private val expandLabel: TextView
    private val expandIcon: ImageView
    private val expanded: View
    private val daily: View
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
        secondaryArrival = findViewById(R.id.forecast_secondary_arrival)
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
        val soonHours = RelativeArrivalTime.SOON_WINDOW.toHours().toInt()
        val laterHours = RelativeArrivalTime.LATER_WINDOW.toHours().toInt()
        val distantHours = RelativeArrivalTime.DISTANT_WINDOW.toHours().toInt()
        findViewById<TextView>(R.id.forecast_soon_title).text =
            formatter.formatWeatherArrival(RelativeArrivalTime.Soon).replaceFirstChar { it.uppercase() }
        findViewById<TextView>(R.id.forecast_later_title).text =
            context.getString(R.string.weather_hour_range, soonHours, laterHours)
        findViewById<TextView>(R.id.forecast_daily_title).text =
            context.getString(R.string.weather_hour_range, laterHours, distantHours)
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
    fun show(prediction: WeatherPrediction, history: Duration?, lastReading: Instant?, maxReadingAge: Duration) {
        val sideCondition = prediction.secondaryCondition
        showHeadline(prediction, history, lastReading, maxReadingAge)
        showSecondary(sideCondition, prediction.primaryForecast?.arrival)
        showAlerts(prediction.alerts)
        val others = prediction.otherConditions.filter { it != sideCondition }.groupBy { it.arrival }
        showConditions(soon, soonList, others[RelativeArrivalTime.Soon].orEmpty())
        showConditions(later, laterList, others[RelativeArrivalTime.Later].orEmpty())
        showConditions(daily, dailyList, others[RelativeArrivalTime.Distant].orEmpty())
        expandToggle.isVisible = later.isVisible || daily.isVisible
        showFooter(history, lastReading)
    }

    private fun showHeadline(
        prediction: WeatherPrediction,
        history: Duration?,
        lastReading: Instant?,
        maxReadingAge: Duration
    ) {
        val primary = prediction.primaryForecast
        val isStale = lastReading != null && Duration.between(lastReading, Instant.now()) > maxReadingAge
        icon.setImageResource(formatter.getWeatherImage(prediction.primary))
        condition.text = formatter.formatWeather(prediction.primary)
        arrival.text = when {
            primary == null && (history ?: Duration.ZERO) < MINIMUM_HISTORY -> context.getString(
                R.string.weather_not_enough_history,
                formatter.formatDuration(MINIMUM_HISTORY, short = true)
            )

            primary == null && isStale -> context.getString(
                R.string.weather_readings_out_of_date,
                formatter.formatDuration(maxReadingAge, short = true)
            )

            else -> formatter.formatWeatherArrival(primary?.arrival).replaceFirstChar { it.uppercase() }
        }
        arrival.isVisible = arrival.text.isNotEmpty()

        probability.text = primary?.probability?.let { formatter.formatPercentage(it * 100) }
        probability.isVisible = primary?.probability != null
    }

    private fun showSecondary(forecast: ForecastCondition?, headlineArrival: RelativeArrivalTime?) {
        secondary.isVisible = forecast != null
        secondaryDivider.isVisible = forecast != null
        forecast ?: return
        secondaryIcon.setImageResource(formatter.getWeatherImage(forecast.condition))
        secondaryCondition.text = formatter.formatWeather(forecast.condition)
        secondaryProbability.text = forecast.probability?.let { formatter.formatPercentage(it * 100) }
        secondaryProbability.isVisible = forecast.probability != null
        secondaryArrival.text = formatter.formatWeatherArrival(forecast.arrival).replaceFirstChar { it.uppercase() }
        secondaryArrival.isVisible = forecast.arrival != headlineArrival
    }

    private fun showAlerts(weatherAlerts: List<WeatherAlert>) {
        alerts.isVisible = weatherAlerts.isNotEmpty()
        alerts.removeAllViews()
        weatherAlerts.forEach {
            val row = inflater.inflate(R.layout.view_weather_alert_row, alerts, false)
            val isSevere = it == WeatherAlert.Storm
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
            title.text = formatAlert(it)
            row.setOnClickListener { _ ->
                Alerts.dialog(context, formatAlert(it), formatAlertDescription(it), cancelText = null)
            }
            alerts.addView(row)
        }
    }

    private fun showConditions(section: View, list: LinearLayout, conditions: List<ForecastCondition>) {
        section.isVisible = conditions.isNotEmpty()
        list.removeAllViews()
        conditions.forEach {
            val row = inflater.inflate(R.layout.view_weather_condition_row, list, false)
            row.findViewById<ImageView>(R.id.condition_icon).setImageResource(formatter.getWeatherImage(it.condition))
            row.findViewById<TextView>(R.id.condition_name).text = formatter.formatWeather(it.condition)
            val chance = row.findViewById<TextView>(R.id.condition_probability)
            chance.text = it.probability?.let { value -> formatter.formatPercentage(value * 100) }
            chance.isVisible = it.probability != null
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

    private fun formatAlert(alert: WeatherAlert): String {
        return when (alert) {
            WeatherAlert.Storm -> context.getString(R.string.weather_storm)
            WeatherAlert.Hot -> context.getString(R.string.hot)
            WeatherAlert.Cold -> context.getString(R.string.cold)
        }
    }

    private fun formatAlertDescription(alert: WeatherAlert): String {
        return when (alert) {
            WeatherAlert.Storm -> context.getString(R.string.weather_alert_storm_description)
            WeatherAlert.Hot -> context.getString(R.string.weather_alert_hot_description)
            WeatherAlert.Cold -> context.getString(R.string.weather_alert_cold_description)
        }
    }

    private companion object {
        val MINIMUM_HISTORY: Duration = Duration.ofHours(2)
        const val PREF_EXPANDED = "pref_weather_forecast_card_expanded"
        val SEVERE_CONDITIONS = setOf(WeatherCondition.Storm, WeatherCondition.Thunderstorm)
    }
}

package com.kylecorry.trail_sense.tools.weather.ui

import android.content.Context
import android.util.AttributeSet
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastCondition

class ForecastTimelineEntryView(context: Context, attrs: AttributeSet? = null) : FrameLayout(context, attrs) {

    private val formatter by lazy { FormatService.getInstance(context) }
    private val weatherFormatter by lazy { WeatherFormatService(context) }

    private val icon: ImageView
    private val condition: TextView
    private val probability: TextView

    init {
        inflate(context, R.layout.view_forecast_timeline_entry, this)
        icon = findViewById(R.id.forecast_entry_icon)
        condition = findViewById(R.id.forecast_entry_condition)
        probability = findViewById(R.id.forecast_entry_probability)
    }

    /**
     * @param forecast null for a period with no predicted weather
     */
    fun show(forecast: ForecastCondition?) {
        icon.setImageResource(weatherFormatter.getWeatherImage(forecast?.condition))
        condition.text = weatherFormatter.formatWeather(forecast?.condition)
        probability.isVisible = forecast != null
        probability.text = forecast?.let { formatter.formatPercentage(it.probability * 100) }
    }
}

package com.kylecorry.trail_sense.tools.weather.ui

import android.content.Context
import android.util.AttributeSet
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastCondition
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastPeriod
import java.time.Instant

class ForecastTimelinePeriodView(context: Context, attrs: AttributeSet? = null) : FrameLayout(context, attrs) {

    private val weatherFormatter by lazy { WeatherFormatService(context) }

    private val time: TextView
    private val entries: LinearLayout

    init {
        inflate(context, R.layout.view_forecast_timeline_period, this)
        time = findViewById(R.id.forecast_period_time)
        entries = findViewById(R.id.forecast_period_entries)
    }

    fun show(issuedAt: Instant, period: ForecastPeriod) {
        time.text = weatherFormatter.formatPeriodTime(issuedAt, period)
        entries.removeAllViews()
        getEntries(period).forEach {
            entries.addView(ForecastTimelineEntryView(context).apply { show(it) })
        }
    }

    companion object {
        /**
         * @return the sky first, then the rest by chance, or a single null when the period has no predicted weather
         */
        fun getEntries(period: ForecastPeriod): List<ForecastCondition?> {
            val conditions = period.conditions.sortedWith(
                compareByDescending<ForecastCondition> { it.condition.isSky }.thenByDescending { it.probability }
            )
            return conditions.ifEmpty { listOf(null) }
        }
    }
}

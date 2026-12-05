package com.kylecorry.trail_sense.tools.weather.ui

import android.content.Context
import android.util.AttributeSet
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast

class ForecastTimelineView(context: Context, attrs: AttributeSet? = null) : HorizontalScrollView(context, attrs) {

    private val periods = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        isBaselineAligned = false
    }

    init {
        isFillViewport = true
        isHorizontalScrollBarEnabled = false
        addView(periods, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    fun show(forecast: WeatherForecast) {
        periods.removeAllViews()
        forecast.periods.forEach {
            val period = ForecastTimelinePeriodView(context).apply { show(forecast.issuedAt, it) }
            periods.addView(period, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 1f))
        }
    }
}

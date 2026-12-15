package com.kylecorry.trail_sense.tools.weather.widgets

import android.content.Context
import android.os.Build
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.lifecycle.Lifecycle
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.navigation.NavigationUtils
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.tools.ui.widgets.ToolWidgetView
import com.kylecorry.trail_sense.tools.tools.widgets.WidgetHelper
import com.kylecorry.trail_sense.tools.tools.widgets.WidgetPreferences
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastCondition
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastPeriod
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast
import com.kylecorry.trail_sense.tools.weather.infrastructure.subsystem.WeatherSubsystem
import com.kylecorry.trail_sense.tools.weather.ui.ForecastTimelinePeriodView
import com.kylecorry.trail_sense.tools.weather.ui.WeatherFormatService
import java.time.Instant

class ForecastTimelineToolWidgetView : ToolWidgetView {

    override fun onInAppEvent(context: Context, event: Lifecycle.Event, triggerUpdate: () -> Unit) {
    }

    override fun getView(context: Context, prefs: WidgetPreferences?): RemoteViews {
        return WidgetHelper.createThemedRemoteViews(context, prefs?.getTheme(), R.layout.widget_layout_forecast_timeline)
    }

    override suspend fun getPopulatedView(context: Context, prefs: WidgetPreferences?): RemoteViews {
        val forecast = WeatherSubsystem.getInstance(context).getWeather()
        val mostEntries = forecast.periods.maxOfOrNull { ForecastTimelinePeriodView.getEntries(it).size } ?: 1
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return getPopulatedView(
                context,
                prefs,
                forecast,
                ForecastTimelineEntryLayout(showConditionNames = true, mostEntries)
            )
        }
        val selector = ForecastTimelineLayoutSelector(mostEntries, context.resources.configuration.fontScale)
        return RemoteViews(
            selector.getBreakpointHeights().associate { height ->
                SizeF(0f, height) to getPopulatedView(context, prefs, forecast, selector.getLayout(height))
            }
        )
    }

    private fun getPopulatedView(
        context: Context,
        prefs: WidgetPreferences?,
        forecast: WeatherForecast,
        layout: ForecastTimelineEntryLayout
    ): RemoteViews {
        val views = getView(context, prefs)
        views.removeAllViews(R.id.widget_forecast_periods)
        forecast.periods.forEach {
            views.addView(
                R.id.widget_forecast_periods,
                getPeriodView(context, forecast.issuedAt, it, layout)
            )
        }
        views.setViewVisibility(
            R.id.widget_forecast_message,
            if (forecast.periods.isEmpty()) View.VISIBLE else View.GONE
        )
        views.setTextViewText(R.id.widget_forecast_message, WeatherFormatService(context).formatNoForecast())
        views.setOnClickPendingIntent(
            R.id.widget_frame,
            NavigationUtils.toolPendingIntent(context, Tools.WEATHER)
        )
        return views
    }

    private fun getPeriodView(
        context: Context,
        issuedAt: Instant,
        period: ForecastPeriod,
        layout: ForecastTimelineEntryLayout
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_forecast_timeline_period)
        views.setTextViewText(
            R.id.widget_forecast_period_time,
            WeatherFormatService(context).formatPeriodTime(issuedAt, period)
        )
        ForecastTimelinePeriodView.getEntries(period).take(layout.entriesPerPeriod).forEach {
            views.addView(R.id.widget_forecast_period_entries, getEntryView(context, it, layout.showConditionNames))
        }
        return views
    }

    /**
     * @param forecast null for a period with no predicted weather, which always shows its name
     */
    private fun getEntryView(context: Context, forecast: ForecastCondition?, showName: Boolean): RemoteViews {
        val weatherFormatter = WeatherFormatService(context)
        val views = RemoteViews(context.packageName, R.layout.widget_forecast_timeline_entry)
        WidgetHelper.setIcon(
            context,
            views,
            R.id.widget_forecast_entry_icon,
            weatherFormatter.getWeatherImage(forecast?.condition),
            ICON_SIZE_DP
        )
        views.setTextViewText(R.id.widget_forecast_entry_condition, weatherFormatter.formatWeather(forecast?.condition))
        views.setViewVisibility(
            R.id.widget_forecast_entry_condition,
            if (showName || forecast == null) View.VISIBLE else View.GONE
        )
        views.setViewVisibility(
            R.id.widget_forecast_entry_probability,
            if (forecast != null) View.VISIBLE else View.GONE
        )
        views.setTextViewText(
            R.id.widget_forecast_entry_probability,
            forecast?.let { FormatService.getInstance(context).formatPercentage(it.probability * 100) }
        )
        return views
    }

    private companion object {
        const val ICON_SIZE_DP = 18f
    }
}

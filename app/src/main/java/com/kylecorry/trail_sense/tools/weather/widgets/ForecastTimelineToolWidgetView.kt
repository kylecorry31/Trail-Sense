package com.kylecorry.trail_sense.tools.weather.widgets

import android.content.Context
import android.os.Build
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.lifecycle.Lifecycle
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.navigation.NavigationUtils
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.tools.ui.widgets.ToolWidgetView
import com.kylecorry.trail_sense.tools.tools.widgets.WidgetHelper
import com.kylecorry.trail_sense.tools.tools.widgets.WidgetPreferences
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastPeriod
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast
import com.kylecorry.trail_sense.tools.weather.infrastructure.subsystem.WeatherSubsystem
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
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return getPopulatedView(context, prefs, forecast, ForecastTimelineLayoutSelector.LARGEST_LAYOUT)
        }
        val layouts = ForecastTimelineLayoutSelector(context.resources.configuration.fontScale).getLayouts()
        return RemoteViews(
            layouts.entries.associate { (height, layout) ->
                SizeF(0f, height) to getPopulatedView(context, prefs, forecast, layout)
            }
        )
    }

    private fun getPopulatedView(
        context: Context,
        prefs: WidgetPreferences?,
        forecast: WeatherForecast,
        layout: ForecastTimelineLayout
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
        layout: ForecastTimelineLayout
    ): RemoteViews {
        val weatherFormatter = WeatherFormatService(context)
        val condition = weatherFormatter.formatPrimaryWeather(period)
        val views = RemoteViews(context.packageName, R.layout.view_forecast_period)
        views.setTextViewText(R.id.forecast_period_time, weatherFormatter.formatPeriodTime(issuedAt, period))
        views.setInt(R.id.forecast_period_time, "setMaxLines", 1)
        WidgetHelper.setIcon(
            context,
            views,
            R.id.forecast_period_icon,
            weatherFormatter.getWeatherImage(period.primaryCondition?.condition),
            layout.iconSizeDp
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setSize(context, views, layout)
        }
        val isConditionShown = layout.conditionLines > 0
        views.setTextViewText(R.id.forecast_period_condition, condition)
        views.setViewVisibility(R.id.forecast_period_condition, if (isConditionShown) View.VISIBLE else View.GONE)
        views.setInt(R.id.forecast_period_condition, "setMaxLines", layout.conditionLines)
        views.setContentDescription(R.id.forecast_period_icon, condition.takeUnless { isConditionShown })
        views.setTextViewText(R.id.forecast_period_chance, weatherFormatter.formatPrecipitationChance(period))
        return views
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun setSize(context: Context, views: RemoteViews, layout: ForecastTimelineLayout) {
        views.setViewLayoutWidth(R.id.forecast_period_icon, layout.iconSizeDp, TypedValue.COMPLEX_UNIT_DIP)
        views.setViewLayoutHeight(R.id.forecast_period_icon, layout.iconSizeDp, TypedValue.COMPLEX_UNIT_DIP)
        views.setViewLayoutMargin(
            R.id.forecast_period_icon,
            RemoteViews.MARGIN_TOP,
            layout.iconMarginDp,
            TypedValue.COMPLEX_UNIT_DIP
        )
        views.setViewLayoutMargin(
            R.id.forecast_period_icon,
            RemoteViews.MARGIN_BOTTOM,
            layout.iconMarginDp,
            TypedValue.COMPLEX_UNIT_DIP
        )
        val horizontal = Resources.dp(context, PERIOD_HORIZONTAL_PADDING_DP).toInt()
        val vertical = Resources.dp(context, layout.verticalPaddingDp).toInt()
        views.setViewPadding(R.id.forecast_period, horizontal, vertical, horizontal, vertical)
    }

    private companion object {
        const val PERIOD_HORIZONTAL_PADDING_DP = 4f
    }
}

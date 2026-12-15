package com.kylecorry.trail_sense.tools.weather.widgets

import android.content.Context
import android.widget.RemoteViews
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.navigation.NavigationUtils
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.tools.ui.widgets.SimpleToolWidgetView
import com.kylecorry.trail_sense.tools.tools.widgets.WidgetHelper
import com.kylecorry.trail_sense.tools.tools.widgets.WidgetPreferences
import com.kylecorry.trail_sense.tools.weather.infrastructure.subsystem.WeatherSubsystem
import com.kylecorry.trail_sense.tools.weather.ui.WeatherFormatService

class WeatherToolWidgetView : SimpleToolWidgetView() {
    override suspend fun getPopulatedView(
        context: Context,
        prefs: WidgetPreferences?
    ): RemoteViews {
        val views = getView(context, prefs)
        val weather = WeatherSubsystem.getInstance(context)
        val formatter = FormatService.getInstance(context)
        val weatherFormatter = WeatherFormatService(context)
        val prefs = UserPreferences(context)
        val forecast = weather.getWeather()
        val observation = forecast.current.observation
        val period = forecast.periods.firstOrNull()
        val primary = period?.primaryCondition?.condition

        views.setTextViewText(TITLE_TEXTVIEW, context.getString(R.string.weather))
        views.setTextViewText(
            SUBTITLE_TEXTVIEW, if (observation != null) {
                context.getString(
                    R.string.dot_separated_pair,
                    weatherFormatter.formatPrimaryWeather(period),
                    formatter.formatTemperature(
                        observation.temperature.convertTo(prefs.temperatureUnits)
                    )
                )
            } else {
                weatherFormatter.formatPrimaryWeather(period)
            }
        )
        WidgetHelper.setIcon(
            context,
            views,
            ICON_IMAGEVIEW,
            weatherFormatter.getWeatherImage(primary)
        )
        views.setOnClickPendingIntent(
            ROOT,
            NavigationUtils.toolPendingIntent(context, Tools.WEATHER)
        )
        return views
    }
}

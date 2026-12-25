package com.kylecorry.trail_sense.tools.astronomy.widgets

import android.content.Context
import android.view.View
import android.widget.RemoteViews
import com.kylecorry.luna.concurrency.onMain
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.declination.DeclinationFactory
import com.kylecorry.trail_sense.shared.navigation.NavigationUtils
import com.kylecorry.trail_sense.shared.sensors.SensorService
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.ChartPeriod
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.SkyCalculator
import com.kylecorry.trail_sense.tools.astronomy.infrastructure.AstronomyViewMode
import com.kylecorry.trail_sense.tools.astronomy.ui.sky.DirectionFrame
import com.kylecorry.trail_sense.tools.astronomy.ui.sky.SkyChartView
import com.kylecorry.trail_sense.tools.astronomy.ui.sky.SkyImageFactory
import com.kylecorry.trail_sense.tools.astronomy.ui.sky.SkyView
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.tools.widgets.ChartToolWidgetViewBase
import com.kylecorry.trail_sense.tools.tools.widgets.WidgetPreferences
import java.time.Instant

class SunAndMoonChartToolWidgetView : ChartToolWidgetViewBase() {

    override suspend fun getPopulatedView(
        context: Context,
        prefs: WidgetPreferences?
    ): RemoteViews {
        val userPrefs = UserPreferences(context)
        val gps = SensorService(context).getGPS(useCache = true)
        val now = Instant.now()
        val showsDirection = prefs?.getSetting(SETTING_VIEW_MODE) == AstronomyViewMode.Direction.value
        val showAtmosphere = userPrefs.astronomy.showAtmosphere
        val sky = SkyCalculator().getSky(
            gps.location,
            now.toZonedDateTime().toLocalDate(),
            includeStarField = showsDirection
        )
        val declination = DeclinationFactory().getDeclinationForNorthReference(userPrefs, gps)

        val views = getView(context, prefs)
        onMain {
            val images = SkyImageFactory(context).getSky(sky, now)
            val view = if (showsDirection) {
                val frame = DirectionFrame(sky, now, declination, showAtmosphere)
                SkyView(context, null).apply { show(frame, images, null) }
            } else {
                val period = ChartPeriod.get(now, now, userPrefs.astronomy.centerSunAndMoon)
                SkyChartView(context, null).apply {
                    showTime = true
                    show(sky, now, images, period, declination, showAtmosphere)
                }
            }
            renderChart(context, views, view)
        }

        views.setViewVisibility(TITLE_TEXTVIEW, View.GONE)

        views.setOnClickPendingIntent(
            ROOT,
            NavigationUtils.toolPendingIntent(context, Tools.ASTRONOMY)
        )
        return views
    }

    companion object {
        const val SETTING_VIEW_MODE = "view_mode"
    }
}

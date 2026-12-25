package com.kylecorry.trail_sense.tools.tides.widgets

import android.content.Context
import android.view.View
import android.widget.LinearLayout
import android.widget.RemoteViews
import android.widget.TextView
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Views
import com.kylecorry.luna.concurrency.onMain
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.navigation.NavigationUtils
import com.kylecorry.trail_sense.tools.tides.infrastructure.TideService
import com.kylecorry.trail_sense.tools.tides.infrastructure.commands.LoadTideSourceCommand
import com.kylecorry.trail_sense.tools.tides.infrastructure.commands.LoadTideTimelineCommand
import com.kylecorry.trail_sense.tools.tides.ui.TideCurveView
import com.kylecorry.trail_sense.tools.tides.ui.TideFormatService
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.tools.widgets.ChartToolWidgetViewBase
import com.kylecorry.trail_sense.tools.tools.widgets.WidgetPreferences
import java.time.ZonedDateTime

class TideChartToolWidgetView : ChartToolWidgetViewBase() {

    override suspend fun getPopulatedView(
        context: Context,
        prefs: WidgetPreferences?
    ): RemoteViews {
        val source = LoadTideSourceCommand(context).execute(useLast = false)
        val now = ZonedDateTime.now()
        val timeline = LoadTideTimelineCommand(TideService(context)).execute(source, now.toLocalDate(), null)
        val views = getView(context, prefs)
        onMain {
            renderChart(context, prefs, views) { themedContext ->
                val chart = TideCurveView(themedContext, null)
                chart.showDaylight = false
                chart.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                    topMargin = Resources.dp(themedContext, 8f).toInt()
                }
                val title = if (timeline.hasPredictions) {
                    chart.showTides(timeline, now.toInstant())
                    TideFormatService(themedContext).formatSourceName(source)
                } else {
                    themedContext.getString(R.string.no_tides)
                }
                val text = Views.text(themedContext, title) as TextView
                text.setTextColor(Resources.androidTextColorPrimary(themedContext))
                text.textAlignment = View.TEXT_ALIGNMENT_CENTER
                Views.linear(listOf(text, chart))
            }
        }

        views.setViewVisibility(TITLE_TEXTVIEW, View.GONE)

        views.setOnClickPendingIntent(
            ROOT,
            NavigationUtils.toolPendingIntent(context, Tools.TIDES)
        )
        return views
    }
}

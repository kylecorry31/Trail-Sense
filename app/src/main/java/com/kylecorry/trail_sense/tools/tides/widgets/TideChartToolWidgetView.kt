package com.kylecorry.trail_sense.tools.tides.widgets

import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils
import android.view.View
import android.widget.LinearLayout
import android.widget.RemoteViews
import android.widget.TextView
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Views
import com.kylecorry.luna.concurrency.onMain
import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.navigation.NavigationUtils
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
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
                val chart = TideCurveView(themedContext, null, MAX_TEXT_SCALE)
                chart.showDaylight = false
                chart.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                    topMargin = Resources.dp(themedContext, 8f).toInt()
                }
                if (timeline.hasPredictions) {
                    chart.showTides(timeline, now.toInstant())
                }
                val title = getTitle(themedContext, source, timeline.getNextTide(now.toInstant()))
                Views.linear(listOf(title, chart))
            }
        }

        views.setViewVisibility(TITLE_TEXTVIEW, View.GONE)

        views.setOnClickPendingIntent(
            ROOT,
            NavigationUtils.toolPendingIntent(context, Tools.TIDES)
        )
        return views
    }

    private fun getTitle(context: Context, source: TideSource, nextTide: Tide?): View {
        val headline = TextView(context).apply {
            text = nextTide?.let {
                context.getString(
                    if (it.isHigh) R.string.high_tide_at else R.string.low_tide_at,
                    FormatService.getInstance(context).formatTime(it.time.toInstant(), includeSeconds = false)
                )
            } ?: context.getString(R.string.no_tides)
            textSize = 20f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Resources.androidTextColorPrimary(context))
        }
        val name = TextView(context).apply {
            text = TideFormatService(context).formatSourceName(source)
            textAlignment = View.TEXT_ALIGNMENT_VIEW_END
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = Resources.dp(context, 10f).toInt()
            }
            setTextColor(Resources.androidTextColorSecondary(context))
        }
        return Views.linear(listOf(headline, name), orientation = LinearLayout.HORIZONTAL)
    }

    private companion object {
        // WHY: The widget has a fixed height, so larger labels leave no room for the curve
        const val MAX_TEXT_SCALE = 1.3f
    }
}

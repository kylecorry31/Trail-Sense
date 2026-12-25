package com.kylecorry.trail_sense.tools.tides.widgets

import android.content.Context
import android.view.View
import android.widget.RemoteViews
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.navigation.NavigationUtils
import com.kylecorry.trail_sense.tools.tides.infrastructure.TideService
import com.kylecorry.trail_sense.tools.tides.infrastructure.commands.LoadTideSourceCommand
import com.kylecorry.trail_sense.tools.tides.infrastructure.commands.LoadTideTimelineCommand
import com.kylecorry.trail_sense.tools.tides.ui.TideFormatService
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.tools.ui.widgets.SimpleToolWidgetView
import com.kylecorry.trail_sense.tools.tools.widgets.WidgetHelper
import com.kylecorry.trail_sense.tools.tools.widgets.WidgetPreferences
import java.time.ZonedDateTime

class TidesToolWidgetView : SimpleToolWidgetView() {

    override suspend fun getPopulatedView(
        context: Context,
        prefs: WidgetPreferences?
    ): RemoteViews {
        val source = LoadTideSourceCommand(context).execute(useLast = false)
        val now = ZonedDateTime.now()
        val nextTide = LoadTideTimelineCommand(TideService(context))
            .getTides(source, now.toLocalDate(), DAYS_TO_SEARCH)
            .flatMap { (_, tides) -> tides }
            .firstOrNull { it.tide.time > now }
            ?.tide

        val views = getView(context, prefs)
        if (nextTide == null) {
            views.setTextViewText(TITLE_TEXTVIEW, context.getString(R.string.no_tides))
            views.setTextViewText(SUBTITLE_TEXTVIEW, TideFormatService(context).formatSourceName(source))
            WidgetHelper.setIcon(context, views, ICON_IMAGEVIEW, R.drawable.ic_tide_table)
        } else {
            views.setTextViewText(
                TITLE_TEXTVIEW,
                context.getString(if (nextTide.isHigh) R.string.next_tide_high else R.string.next_tide_low)
            )
            views.setTextViewText(
                SUBTITLE_TEXTVIEW,
                FormatService.getInstance(context).formatTime(nextTide.time.toInstant(), includeSeconds = false)
            )
            views.setViewVisibility(ICON_IMAGEVIEW, View.GONE)
            views.setViewVisibility(ICON_IMAGEVIEW_TEXT_COLOR, View.VISIBLE)
            WidgetHelper.setIcon(
                context,
                views,
                ICON_IMAGEVIEW_TEXT_COLOR,
                if (nextTide.isHigh) R.drawable.ic_arrow_up else R.drawable.ic_arrow_down
            )
        }
        views.setOnClickPendingIntent(
            ROOT,
            NavigationUtils.toolPendingIntent(context, Tools.TIDES)
        )
        return views
    }

    private companion object {
        const val DAYS_TO_SEARCH = 3L
    }
}

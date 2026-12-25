package com.kylecorry.trail_sense.tools.tools.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.lifecycle.Lifecycle
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Views
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.tools.tools.ui.widgets.ToolWidgetView

abstract class ChartToolWidgetViewBase : ToolWidgetView {
    private val LAYOUT = R.layout.widget_layout_chart
    protected val ROOT = R.id.widget_frame
    protected val TITLE_TEXTVIEW = R.id.widget_title
    protected val CHART = R.id.widget_chart

    override fun onInAppEvent(context: Context, event: Lifecycle.Event, triggerUpdate: () -> Unit) {
    }

    /**
     * @param prefs the preferences of the home screen widget, or null if it's shown in the app
     * @param createView creates the chart using the colors of the provided context
     */
    protected fun renderChart(
        context: Context,
        prefs: WidgetPreferences?,
        views: RemoteViews,
        createView: (Context) -> View
    ) {
        if (prefs == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            views.setImageViewBitmap(CHART, renderBitmap(context, createView))
            return
        }

        // WHY: Widgets aren't updated when the system theme changes, so the launcher has to be given both versions
        val (day, night) = listOf(false, true).map { isNight ->
            val themedContext = WidgetHelper.createThemedContext(context, prefs.getTheme(), isNight)
            Icon.createWithBitmap(renderBitmap(themedContext, createView))
        }
        views.setIcon(CHART, "setImageIcon", day, night)
    }

    private fun renderBitmap(context: Context, createView: (Context) -> View): Bitmap {
        val width = Resources.dp(context, 400f).toInt()
        val height = Resources.dp(context, 200f).toInt()
        return Views.renderViewAsBitmap(createView(context), width, height)
    }

    override fun getView(context: Context, prefs: WidgetPreferences?): RemoteViews {
        return WidgetHelper.createThemedRemoteViews(context, prefs?.getTheme(), LAYOUT)
    }
}

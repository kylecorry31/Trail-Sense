package com.kylecorry.trail_sense.tools.tools.widgets

import android.content.Context
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools

object WidgetBroadcastManager {

    fun setup(context: Context) {
        val allWidgets = Tools.getTools(context, false)
            .flatMap { it.widgets }

        val widgetsByBroadcast = allWidgets
            .flatMap { widget -> widget.updateBroadcasts.map { it to widget } }
            .groupBy({ it.first }, { it.second })

        widgetsByBroadcast.forEach { (broadcastId, widgets) ->
            Tools.subscribe(broadcastId) { _ ->
                widgets.forEach {
                    Tools.triggerWidgetUpdate(context, it)
                }
            }
        }
    }
}

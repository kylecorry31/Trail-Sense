package com.kylecorry.trail_sense.tools.tools.widgets

import android.content.Context
import com.kylecorry.andromeda.widgets.Widgets
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import kotlinx.coroutines.delay

object WidgetBroadcastManager {

    fun setup(context: Context) {
        val allWidgets = Tools.getTools(context, false)
            .flatMap { it.widgets }

        allWidgets.forEach { widget ->
            widget.updateBroadcasts.forEach { broadcastId ->
                Tools.subscribe(broadcastId) { _ ->
                    Tools.triggerInAppWidgetUpdate(widget)
                }
                Tools.subscribe(broadcastId) { _ ->
                    Widgets.requestUpdate(context, widget.widgetClass)
                    delay(widget.minimumHomeScreenUpdateInterval.toMillis())
                }
            }
        }
    }
}

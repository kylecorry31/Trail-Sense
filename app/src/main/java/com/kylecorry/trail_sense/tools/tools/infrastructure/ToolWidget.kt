package com.kylecorry.trail_sense.tools.tools.infrastructure

import android.appwidget.AppWidgetProvider
import android.content.Context
import com.kylecorry.trail_sense.tools.tools.ui.widgets.ToolWidgetView
import java.time.Duration

data class ToolWidget(
    val id: String,
    val name: String,
    val size: ToolSummarySize = ToolSummarySize.Full,
    val widgetView: ToolWidgetView,
    val widgetClass: Class<out AppWidgetProvider>,
    val updateBroadcasts: List<String> = emptyList(),
    val minimumHomeScreenUpdateInterval: Duration = Duration.ZERO,
    val isEnabled: (context: Context) -> Boolean = { true },
    val usesLocation: Boolean = false,
    val canPlaceOnHomeScreen: Boolean = true,
    val canPlaceInApp: Boolean = true
)

enum class ToolSummarySize {
    Half,
    Full,
    TallFull
}

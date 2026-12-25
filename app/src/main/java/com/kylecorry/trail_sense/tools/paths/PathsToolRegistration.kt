package com.kylecorry.trail_sense.tools.paths

import android.content.Context
import android.os.Bundle
import androidx.navigation.fragment.findNavController
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.notify.Notify
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.automations.Automation
import com.kylecorry.trail_sense.shared.extensions.getLongProperty
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.DefaultMapLayerDefinitions
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.MapLayerDefinition
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.MapLayerPreference
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.MapLayerPreferenceType
import com.kylecorry.trail_sense.shared.navigateWithAnimation
import com.kylecorry.trail_sense.tools.paths.infrastructure.persistence.PathService
import com.kylecorry.trail_sense.tools.paths.infrastructure.services.BacktrackService
import com.kylecorry.trail_sense.tools.paths.map_layers.PathGeoJsonSource
import com.kylecorry.trail_sense.tools.paths.quickactions.QuickActionBacktrack
import com.kylecorry.trail_sense.tools.paths.services.BacktrackToolService
import com.kylecorry.trail_sense.tools.paths.ui.PathBackgroundColor
import com.kylecorry.trail_sense.tools.paths.widgets.AppWidgetBacktrack
import com.kylecorry.trail_sense.tools.paths.widgets.BacktrackToolWidgetView
import com.kylecorry.trail_sense.tools.sensors.SensorsToolRegistration
import com.kylecorry.trail_sense.tools.tools.infrastructure.Action
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tool
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolAction
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolBroadcast
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolCategory
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolNotificationChannel
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolNotificationChannelGroup
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolQuickAction
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolQuickActionType
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolRegistration
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolSummarySize
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolWidget
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.tools.infrastructure.diagnostics.ToolDiagnosticFactory

object PathsToolRegistration : ToolRegistration {
    override fun getTool(context: Context): Tool {
        val backtrack = BacktrackToolService(context)
        return Tool(
            Tools.PATHS,
            context.getString(R.string.paths),
            R.drawable.ic_tool_backtrack,
            R.id.fragmentBacktrack,
            ToolCategory.Location,
            guideId = R.raw.guide_tool_paths,
            settingsNavAction = R.id.pathsSettingsFragment,
            quickActions = listOf(
                ToolQuickAction(
                    Tools.QUICK_ACTION_BACKTRACK,
                    context.getString(R.string.backtrack),
                    ::QuickActionBacktrack,
                    ToolQuickActionType.Toggle
                )
            ),
            additionalNavigationIds = listOf(
                R.id.pathDetailsFragment
            ),
            tiles = listOf(
                "com.kylecorry.trail_sense.tools.paths.tiles.BacktrackTile"
            ),
            widgets = listOf(
                ToolWidget(
                    WIDGET_BACKTRACK,
                    context.getString(R.string.backtrack),
                    ToolSummarySize.Half,
                    BacktrackToolWidgetView(),
                    AppWidgetBacktrack::class.java,
                    updateBroadcasts = listOf(
                        BROADCAST_PATHS_CHANGED,
                        BROADCAST_BACKTRACK_STATE_CHANGED
                    )
                )
            ),
            notificationChannelGroups = listOf(
                ToolNotificationChannelGroup(NOTIFICATION_CHANNEL_GROUP_PATHS, context.getString(R.string.paths))
            ),
            notificationChannels = listOf(
                ToolNotificationChannel(
                    BacktrackService.FOREGROUND_CHANNEL_ID,
                    context.getString(R.string.backtrack),
                    context.getString(R.string.backtrack_notification_channel_description),
                    Notify.CHANNEL_IMPORTANCE_LOW,
                    muteSound = true,
                    groupId = NOTIFICATION_CHANNEL_GROUP_PATHS
                )
            ),
            services = listOf(backtrack),
            diagnostics = listOf(
                ToolDiagnosticFactory.externalStorage(context),
                ToolDiagnosticFactory.gps(context),
                *ToolDiagnosticFactory.altimeter(context),
                *ToolDiagnosticFactory.compass(context),
                ToolDiagnosticFactory.backgroundLocation(context),
                ToolDiagnosticFactory.notification(
                    BacktrackService.FOREGROUND_CHANNEL_ID,
                    context.getString(R.string.backtrack)
                ),
                ToolDiagnosticFactory.powerSaver(context),
                ToolDiagnosticFactory.backgroundService(context)
            ).distinctBy { it.id },
            broadcasts = listOf(
                ToolBroadcast(
                    BROADCAST_BACKTRACK_ENABLED,
                    "Backtrack enabled"
                ),
                ToolBroadcast(
                    BROADCAST_BACKTRACK_DISABLED,
                    "Backtrack disabled"
                ),
                ToolBroadcast(
                    BROADCAST_BACKTRACK_STATE_CHANGED,
                    "Backtrack state changed"
                ),
                ToolBroadcast(
                    BROADCAST_BACKTRACK_FREQUENCY_CHANGED,
                    "Backtrack frequency changed"
                ),
                ToolBroadcast(
                    BROADCAST_PATHS_CHANGED,
                    "Paths changed"
                )
            ),
            actions = listOf(
                ToolAction(
                    ACTION_START_BACKTRACK,
                    "Start backtrack",
                    Action { _, data -> backtrack.enable(data.getBoolean(Automation.PARAM_AUTOMATED)) }
                ),
                ToolAction(
                    ACTION_STOP_BACKTRACK,
                    "Stop backtrack",
                    Action { _, data -> backtrack.disable(data.getBoolean(Automation.PARAM_AUTOMATED)) },
                    isEnabled = { backtrack.isEnabled() }
                ),
                ToolAction(
                    ACTION_RESUME_BACKTRACK,
                    "Resume backtrack",
                    Action { _, _ -> backtrack.restart() }
                ),
                ToolAction(
                    ACTION_PAUSE_BACKTRACK,
                    "Pause backtrack",
                    Action { _, _ -> backtrack.stop() }
                )
            ),
            initialize = {
                DependencyRegistry.addSingleton(PathService.getInstance(it))
            },
            mapLayers = listOf(
                MapLayerDefinition(
                    PathGeoJsonSource.SOURCE_ID,
                    context.getString(R.string.paths),
                    description = context.getString(R.string.map_layer_paths_description),
                    preferences = listOf(
                        MapLayerPreference(
                            id = DefaultMapLayerDefinitions.BACKGROUND_COLOR,
                            title = context.getString(R.string.background_color),
                            type = MapLayerPreferenceType.Enum,
                            values = listOf(
                                context.getString(R.string.none) to PathBackgroundColor.None.id.toString(),
                                context.getString(R.string.color_black) to PathBackgroundColor.Black.id.toString(),
                                context.getString(R.string.color_white) to PathBackgroundColor.White.id.toString(),
                            ),
                            defaultValue = PathGeoJsonSource.DEFAULT_BACKGROUND_COLOR.id.toString(),
                        ),
                        MapLayerPreference(
                            id = DefaultMapLayerDefinitions.BACKGROUND_MATCHES_LINE_STYLE,
                            title = context.getString(R.string.match_background_to_line_style),
                            type = MapLayerPreferenceType.Switch,
                            defaultValue = DefaultMapLayerDefinitions.DEFAULT_BACKGROUND_MATCHES_LINE_STYLE,
                        )
                    ),
                    openFeature = { feature, fragment ->
                        feature.getLongProperty(PathGeoJsonSource.PROPERTY_PATH_ID)?.let {
                            fragment.findNavController().navigateWithAnimation(
                                R.id.pathDetailsFragment,
                                Bundle().apply { putLong("path_id", it) }
                            )
                        }
                    },
                    geoJsonSource = ::PathGeoJsonSource,
                    refreshBroadcasts = listOf(
                        SensorsToolRegistration.BROADCAST_LOCATION_CHANGED,
                        BROADCAST_PATHS_CHANGED
                    )
                )
            )
        )
    }

    const val BROADCAST_BACKTRACK_ENABLED = "paths-broadcast-backtrack-enabled"
    const val BROADCAST_BACKTRACK_DISABLED = "paths-broadcast-backtrack-disabled"
    const val BROADCAST_BACKTRACK_STATE_CHANGED = "paths-broadcast-backtrack-state-changed"
    const val BROADCAST_BACKTRACK_FREQUENCY_CHANGED = "paths-broadcast-backtrack-frequency-changed"
    const val BROADCAST_PATHS_CHANGED = "paths-broadcast-backtrack-paths-changed"

    const val BROADCAST_PARAM_BACKTRACK_FREQUENCY = "paths-broadcast-param-backtrack-frequency"

    const val ACTION_START_BACKTRACK = "paths-action-start-backtrack"
    const val ACTION_STOP_BACKTRACK = "paths-action-stop-backtrack"
    const val ACTION_PAUSE_BACKTRACK = "paths-action-pause-backtrack"
    const val ACTION_RESUME_BACKTRACK = "paths-action-resume-backtrack"

    const val SERVICE_BACKTRACK = "paths-service-backtrack"

    const val WIDGET_BACKTRACK = "paths-widget-backtrack"
    const val NOTIFICATION_CHANNEL_GROUP_PATHS = "paths"
}

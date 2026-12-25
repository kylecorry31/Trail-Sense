package com.kylecorry.trail_sense.tools.navigation

import android.content.Context
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.notify.Notify
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.DefaultMapLayerDefinitions
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.MapLayerDefinition
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.MapLayerPreference
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.MapLayerPreferenceType
import com.kylecorry.trail_sense.tools.navigation.infrastructure.Navigator
import com.kylecorry.trail_sense.tools.navigation.infrastructure.alerts.NavigationAlertMonitor
import com.kylecorry.trail_sense.tools.navigation.infrastructure.background.BackgroundNavigationAlerter
import com.kylecorry.trail_sense.tools.navigation.map_layers.NavigationGeoJsonSource
import com.kylecorry.trail_sense.tools.navigation.services.BackgroundNavigationToolService
import com.kylecorry.trail_sense.tools.paths.ui.PathBackgroundColor
import com.kylecorry.trail_sense.tools.sensors.SensorsToolRegistration
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tool
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolBroadcast
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolCategory
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolNotificationChannel
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolNotificationChannelGroup
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolRegistration
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.tools.infrastructure.diagnostics.ToolDiagnosticFactory

object NavigationToolRegistration : ToolRegistration {
    override fun getTool(context: Context): Tool {
        val alertChannels = getAlertChannels(context)
        return Tool(
            Tools.NAVIGATION,
            context.getString(R.string.navigation),
            R.drawable.ic_compass_icon,
            R.id.action_navigation,
            ToolCategory.Location,
            guideId = R.raw.guide_tool_navigation,
            settingsNavAction = R.id.navigationSettingsFragment,
            quickActions = listOf(
                SensorsToolRegistration.getRecalibrateAltimeterQuickAction(context)
            ),
            diagnostics = listOf(
                *ToolDiagnosticFactory.sightingCompass(context),
                ToolDiagnosticFactory.gps(context),
                *ToolDiagnosticFactory.altimeter(context),
                ToolDiagnosticFactory.pedometer(context),
                *alertChannels.map { ToolDiagnosticFactory.notification(it.id, it.name) }.toTypedArray(),
            ).distinctBy { it.id },
            initialize = {
                DependencyRegistry.addSingleton(Navigator.getInstance(it))
                DependencyRegistry.addSingleton(NavigationAlertMonitor.getInstance(it))
            },
            mapLayers = listOf(
                MapLayerDefinition(
                    NavigationGeoJsonSource.SOURCE_ID,
                    context.getString(R.string.navigation),
                    description = context.getString(R.string.map_layer_navigation_description),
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
                            defaultValue = NavigationGeoJsonSource.DEFAULT_BACKGROUND_COLOR.id.toString(),
                        ),
                        MapLayerPreference(
                            id = DefaultMapLayerDefinitions.BACKGROUND_MATCHES_LINE_STYLE,
                            title = context.getString(R.string.match_background_to_line_style),
                            type = MapLayerPreferenceType.Switch,
                            defaultValue = DefaultMapLayerDefinitions.DEFAULT_BACKGROUND_MATCHES_LINE_STYLE,
                        ),
                        MapLayerPreference(
                            id = NavigationGeoJsonSource.SHOW_ENDPOINTS,
                            title = context.getString(R.string.map_layer_navigation_show_endpoints),
                            type = MapLayerPreferenceType.Switch,
                            defaultValue = false
                        )
                    ),
                    geoJsonSource = ::NavigationGeoJsonSource,
                    refreshBroadcasts = listOf(
                        SensorsToolRegistration.BROADCAST_LOCATION_CHANGED,
                        BROADCAST_DESTINATION_CHANGED
                    )
                )
            ),
            notificationChannelGroups = listOf(
                ToolNotificationChannelGroup(
                    NOTIFICATION_CHANNEL_GROUP_NAVIGATION,
                    context.getString(R.string.navigation)
                )
            ),
            notificationChannels = listOf(
                ToolNotificationChannel(
                    BackgroundNavigationAlerter.CHANNEL_ID,
                    context.getString(R.string.background_navigation),
                    context.getString(R.string.background_navigation_description),
                    Notify.CHANNEL_IMPORTANCE_LOW,
                    muteSound = true,
                    groupId = NOTIFICATION_CHANNEL_GROUP_NAVIGATION
                )
            ) + alertChannels,
            services = listOf(BackgroundNavigationToolService(context)),
            broadcasts = listOf(
                ToolBroadcast(
                    BROADCAST_DESTINATION_CHANGED,
                    "Destination changed"
                ),
                ToolBroadcast(
                    BROADCAST_GUIDANCE_CHANGED,
                    "Guidance changed"
                ),
                ToolBroadcast(
                    BROADCAST_NAVIGATION_STARTED,
                    "Navigation started"
                ),
                ToolBroadcast(
                    BROADCAST_NAVIGATION_STOPPED,
                    "Navigation stopped"
                )
            )
        )
    }

    private fun getAlertChannels(context: Context): List<ToolNotificationChannel> {
        val arrived = context.getString(R.string.navigation_arrived)
        val offTrack = context.getString(R.string.navigation_off_track)
        return listOf(
            getAlertChannel(context, NOTIFICATION_CHANNEL_ARRIVED_ALERT, arrived, isAlarm = false),
            getAlertChannel(context, NOTIFICATION_CHANNEL_ARRIVED_ALARM, arrived, isAlarm = true),
            getAlertChannel(context, NOTIFICATION_CHANNEL_OFF_TRACK_ALERT, offTrack, isAlarm = false),
            getAlertChannel(context, NOTIFICATION_CHANNEL_OFF_TRACK_ALARM, offTrack, isAlarm = true)
        )
    }

    private fun getAlertChannel(
        context: Context,
        id: String,
        name: String,
        isAlarm: Boolean
    ): ToolNotificationChannel {
        val channelName = if (isAlarm) {
            context.getString(R.string.parenthesized_pair, name, context.getString(R.string.alarm))
        } else {
            name
        }
        return ToolNotificationChannel(
            id,
            channelName,
            name,
            Notify.CHANNEL_IMPORTANCE_HIGH,
            isAlarm = isAlarm,
            groupId = NOTIFICATION_CHANNEL_GROUP_NAVIGATION
        )
    }

    const val NOTIFICATION_CHANNEL_GROUP_NAVIGATION = "navigation"
    const val NOTIFICATION_CHANNEL_ARRIVED_ALERT = "navigation-arrived-alert"
    const val NOTIFICATION_CHANNEL_ARRIVED_ALARM = "navigation-arrived-alarm"
    const val NOTIFICATION_CHANNEL_OFF_TRACK_ALERT = "navigation-off-track-alert"
    const val NOTIFICATION_CHANNEL_OFF_TRACK_ALARM = "navigation-off-track-alarm"
    const val SERVICE_BACKGROUND_NAVIGATION = "navigation-service-background-navigation"
    const val MAP_ID = "navigation"
    const val BROADCAST_DESTINATION_CHANGED = "navigation-broadcast-destination-changed"
    const val BROADCAST_GUIDANCE_CHANGED = "navigation-broadcast-guidance-changed"
    const val BROADCAST_NAVIGATION_STARTED = "navigation-broadcast-navigation-started"
    const val BROADCAST_NAVIGATION_STOPPED = "navigation-broadcast-navigation-stopped"
}

package com.kylecorry.trail_sense.tools.astronomy

import android.content.Context
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.notify.Notify
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.MapLayerDefinition
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.MapLayerPreference
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.MapLayerPreferenceType
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.MapLayerType
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomySubsystem
import com.kylecorry.trail_sense.tools.astronomy.infrastructure.AstronomyViewMode
import com.kylecorry.trail_sense.tools.astronomy.infrastructure.commands.AstronomyAlertCommand
import com.kylecorry.trail_sense.tools.astronomy.infrastructure.commands.SunriseAlarmCommand
import com.kylecorry.trail_sense.tools.astronomy.infrastructure.commands.SunsetAlarmCommand
import com.kylecorry.trail_sense.tools.astronomy.map_layers.LunarEclipseTileSource
import com.kylecorry.trail_sense.tools.astronomy.map_layers.NightTileSource
import com.kylecorry.trail_sense.tools.astronomy.map_layers.SolarEclipseTileSource
import com.kylecorry.trail_sense.tools.astronomy.quickactions.QuickActionNightMode
import com.kylecorry.trail_sense.tools.astronomy.quickactions.QuickActionSunriseAlert
import com.kylecorry.trail_sense.tools.astronomy.quickactions.QuickActionSunsetAlert
import com.kylecorry.trail_sense.tools.astronomy.services.AstronomyAlertsToolService
import com.kylecorry.trail_sense.tools.astronomy.services.SunriseAlertsToolService
import com.kylecorry.trail_sense.tools.astronomy.services.SunsetAlertsToolService
import com.kylecorry.trail_sense.tools.astronomy.widgets.AppWidgetMoon
import com.kylecorry.trail_sense.tools.astronomy.widgets.AppWidgetSun
import com.kylecorry.trail_sense.tools.astronomy.widgets.AppWidgetSunAndMoonChart
import com.kylecorry.trail_sense.tools.astronomy.widgets.MoonToolWidgetView
import com.kylecorry.trail_sense.tools.astronomy.widgets.SunAndMoonChartToolWidgetView
import com.kylecorry.trail_sense.tools.astronomy.widgets.SunToolWidgetView
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tool
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolBroadcast
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolCategory
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolNotificationChannel
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolNotificationChannelGroup
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolQuickAction
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolRegistration
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolSummarySize
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolWidget
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolWidgetSetting
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.tools.infrastructure.diagnostics.ToolDiagnosticFactory
import java.time.Duration

object AstronomyToolRegistration : ToolRegistration {
    override fun getTool(context: Context): Tool {
        return Tool(
            Tools.ASTRONOMY,
            context.getString(R.string.astronomy),
            R.drawable.ic_astronomy,
            R.id.action_astronomy,
            ToolCategory.Time,
            guideId = R.raw.guide_tool_astronomy,
            settingsNavAction = R.id.astronomySettingsFragment,
            statusBarExtendedNavigationIds = listOf(R.id.action_astronomy),
            quickActions = listOf(
                ToolQuickAction(
                    Tools.QUICK_ACTION_SUNSET_ALERT,
                    context.getString(R.string.sunset_alerts),
                    ::QuickActionSunsetAlert
                ),
                ToolQuickAction(
                    Tools.QUICK_ACTION_SUNRISE_ALERT,
                    context.getString(R.string.sunrise_alerts),
                    ::QuickActionSunriseAlert
                ),
                ToolQuickAction(
                    Tools.QUICK_ACTION_NIGHT_MODE,
                    context.getString(R.string.night),
                    ::QuickActionNightMode
                )
            ),
            widgets = listOf(
                ToolWidget(
                    WIDGET_SUN,
                    context.getString(R.string.sun),
                    ToolSummarySize.Half,
                    SunToolWidgetView(),
                    AppWidgetSun::class.java,
                    usesLocation = true
                ),
                ToolWidget(
                    WIDGET_MOON,
                    context.getString(R.string.moon),
                    ToolSummarySize.Half,
                    MoonToolWidgetView(),
                    AppWidgetMoon::class.java,
                    usesLocation = true
                ),
                ToolWidget(
                    WIDGET_SUN_AND_MOON_CHART,
                    context.getString(R.string.sun_moon_chart),
                    ToolSummarySize.Full,
                    SunAndMoonChartToolWidgetView(),
                    AppWidgetSunAndMoonChart::class.java,
                    usesLocation = true,
                    settings = listOf(
                        ToolWidgetSetting(
                            SunAndMoonChartToolWidgetView.SETTING_VIEW_MODE,
                            context.getString(R.string.pref_astronomy_view_mode_title),
                            listOf(
                                AstronomyViewMode.Time.value to context.getString(R.string.time),
                                AstronomyViewMode.Direction.value to context.getString(R.string.direction)
                            )
                        )
                    )
                )
            ),
            notificationChannelGroups = listOf(
                ToolNotificationChannelGroup(NOTIFICATION_CHANNEL_GROUP_ASTRONOMY, context.getString(R.string.astronomy))
            ),
            notificationChannels = listOf(
                ToolNotificationChannel(
                    NOTIFICATION_CHANNEL_SUNSET_ALERT,
                    context.getString(R.string.sunset_alert_channel_title),
                    context.getString(R.string.sunset_alerts),
                    Notify.CHANNEL_IMPORTANCE_HIGH,
                    false,
                    groupId = NOTIFICATION_CHANNEL_GROUP_ASTRONOMY
                ),
                ToolNotificationChannel(
                    NOTIFICATION_CHANNEL_SUNSET_ALARM,
                    context.getString(
                        R.string.parenthesized_pair,
                        context.getString(R.string.sunset_alert_channel_title),
                        context.getString(R.string.alarm)
                    ),
                    context.getString(R.string.sunset_alerts),
                    Notify.CHANNEL_IMPORTANCE_HIGH,
                    isAlarm = true,
                    groupId = NOTIFICATION_CHANNEL_GROUP_ASTRONOMY
                ),
                ToolNotificationChannel(
                    NOTIFICATION_CHANNEL_SUNRISE_ALERT,
                    context.getString(R.string.sunrise_alert_channel_title),
                    context.getString(R.string.sunrise_alerts),
                    Notify.CHANNEL_IMPORTANCE_HIGH,
                    false,
                    groupId = NOTIFICATION_CHANNEL_GROUP_ASTRONOMY
                ),
                ToolNotificationChannel(
                    NOTIFICATION_CHANNEL_SUNRISE_ALARM,
                    context.getString(
                        R.string.parenthesized_pair,
                        context.getString(R.string.sunrise_alert_channel_title),
                        context.getString(R.string.alarm)
                    ),
                    context.getString(R.string.sunrise_alerts),
                    Notify.CHANNEL_IMPORTANCE_HIGH,
                    isAlarm = true,
                    groupId = NOTIFICATION_CHANNEL_GROUP_ASTRONOMY
                ),
                ToolNotificationChannel(
                    AstronomyAlertCommand.NOTIFICATION_CHANNEL,
                    context.getString(R.string.astronomy_alerts),
                    context.getString(R.string.astronomy_alerts),
                    Notify.CHANNEL_IMPORTANCE_LOW,
                    false,
                    groupId = NOTIFICATION_CHANNEL_GROUP_ASTRONOMY
                )
            ),
            services = listOf(
                SunsetAlertsToolService(context),
                AstronomyAlertsToolService(context),
                SunriseAlertsToolService(context)
            ),
            diagnostics = listOf(
                ToolDiagnosticFactory.gps(context),
                ToolDiagnosticFactory.backgroundLocation(context),
                ToolDiagnosticFactory.alarm(context),
                ToolDiagnosticFactory.notification(
                    SunsetAlarmCommand.NOTIFICATION_CHANNEL_ID,
                    context.getString(R.string.sunset_alerts)
                ),
                ToolDiagnosticFactory.notification(
                    NOTIFICATION_CHANNEL_SUNSET_ALARM,
                    context.getString(
                        R.string.parenthesized_pair,
                        context.getString(R.string.sunset_alerts),
                        context.getString(R.string.alarm)
                    )
                ),
                ToolDiagnosticFactory.notification(
                    SunriseAlarmCommand.NOTIFICATION_CHANNEL_ID,
                    context.getString(R.string.sunrise_alerts)
                ),
                ToolDiagnosticFactory.notification(
                    NOTIFICATION_CHANNEL_SUNRISE_ALARM,
                    context.getString(
                        R.string.parenthesized_pair,
                        context.getString(R.string.sunrise_alerts),
                        context.getString(R.string.alarm)
                    )
                ),
                ToolDiagnosticFactory.notification(
                    AstronomyAlertCommand.NOTIFICATION_CHANNEL,
                    context.getString(R.string.astronomy_alerts)
                )
            ),
            broadcasts = listOf(
                ToolBroadcast(
                    BROADCAST_SUNSET_ALERTS_ENABLED,
                    "Sunset alerts enabled"
                ),
                ToolBroadcast(
                    BROADCAST_SUNSET_ALERTS_DISABLED,
                    "Sunset alerts disabled"
                ),
                ToolBroadcast(
                    BROADCAST_SUNSET_ALERTS_STATE_CHANGED,
                    "Sunset alerts state changed"
                )
            ),
            mapLayers = listOf(
                MapLayerDefinition(
                    SolarEclipseTileSource.SOURCE_ID,
                    context.getString(R.string.solar_eclipse),
                    layerType = MapLayerType.Tile,
                    description = context.getString(R.string.map_layer_solar_eclipse_description),
                    preferences = listOf(
                        MapLayerPreference(
                            id = SolarEclipseTileSource.SMOOTH,
                            title = context.getString(R.string.smooth),
                            type = MapLayerPreferenceType.Switch,
                            defaultValue = SolarEclipseTileSource.DEFAULT_SMOOTH,
                        ),
                        MapLayerPreference(
                            id = SolarEclipseTileSource.SHOW_PATH,
                            title = context.getString(R.string.show_path),
                            type = MapLayerPreferenceType.Switch,
                            defaultValue = SolarEclipseTileSource.DEFAULT_SHOW_PATH,
                        ),
                    ),
                    tileSource = ::SolarEclipseTileSource,
                    isTimeDependent = true,
                    refreshInterval = Duration.ofMinutes(2)
                ),
                MapLayerDefinition(
                    LunarEclipseTileSource.SOURCE_ID,
                    context.getString(R.string.lunar_eclipse),
                    layerType = MapLayerType.Tile,
                    description = context.getString(R.string.map_layer_lunar_eclipse_description),
                    preferences = listOf(
                        MapLayerPreference(
                            id = LunarEclipseTileSource.SHOW_PATH,
                            title = context.getString(R.string.show_path),
                            type = MapLayerPreferenceType.Switch,
                            defaultValue = LunarEclipseTileSource.DEFAULT_SHOW_PATH,
                        ),
                    ),
                    tileSource = ::LunarEclipseTileSource,
                    isTimeDependent = true,
                    refreshInterval = Duration.ofMinutes(2)
                ),
                MapLayerDefinition(
                    NightTileSource.SOURCE_ID,
                    context.getString(R.string.night),
                    layerType = MapLayerType.Tile,
                    description = context.getString(R.string.map_layer_night_description),
                    preferences = listOf(
                        MapLayerPreference(
                            id = NightTileSource.SMOOTH,
                            title = context.getString(R.string.smooth),
                            type = MapLayerPreferenceType.Switch,
                            defaultValue = NightTileSource.DEFAULT_SMOOTH,
                        ),
                    ),
                    tileSource = ::NightTileSource,
                    isTimeDependent = true,
                    refreshInterval = Duration.ofMinutes(1)
                )
            ),
            initialize = {
                DependencyRegistry.addSingleton(AstronomySubsystem.getInstance(it))
            }
        )
    }

    const val BROADCAST_SUNSET_ALERTS_ENABLED = "astronomy-broadcast-sunset-alerts-enabled"
    const val BROADCAST_SUNSET_ALERTS_DISABLED = "astronomy-broadcast-sunset-alerts-disabled"
    const val BROADCAST_SUNSET_ALERTS_STATE_CHANGED =
        "astronomy-broadcast-sunset-alerts-state-changed"

    const val BROADCAST_SUNRISE_ALERTS_ENABLED = "astronomy-broadcast-sunrise-alerts-enabled"
    const val BROADCAST_SUNRISE_ALERTS_DISABLED = "astronomy-broadcast-sunrise-alerts-disabled"
    const val BROADCAST_SUNRISE_ALERTS_STATE_CHANGED =
        "astronomy-broadcast-sunrise-alerts-state-changed"

    const val SERVICE_SUNSET_ALERTS = "astronomy-service-sunset-alerts"
    const val SERVICE_SUNRISE_ALERTS = "astronomy-service-sunrise-alerts"
    const val SERVICE_ASTRONOMY_ALERTS = "astronomy-service-astronomy-alerts"

    const val WIDGET_SUN = "astronomy-widget-sun"
    const val WIDGET_MOON = "astronomy-widget-moon"
    const val WIDGET_SUN_AND_MOON_CHART = "astronomy-widget-sun-and-moon-chart"

    const val NOTIFICATION_CHANNEL_SUNRISE_ALERT = SunriseAlarmCommand.NOTIFICATION_CHANNEL_ID
    const val NOTIFICATION_CHANNEL_SUNSET_ALERT = SunsetAlarmCommand.NOTIFICATION_CHANNEL_ID
    const val NOTIFICATION_CHANNEL_SUNRISE_ALARM = "sunrise-alarm"
    const val NOTIFICATION_CHANNEL_SUNSET_ALARM = "sunset-alarm"
    const val NOTIFICATION_CHANNEL_GROUP_ASTRONOMY = "astronomy"
}

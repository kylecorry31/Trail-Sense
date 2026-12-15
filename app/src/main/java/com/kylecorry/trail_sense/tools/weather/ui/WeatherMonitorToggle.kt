package com.kylecorry.trail_sense.tools.weather.ui

import androidx.fragment.app.Fragment
import com.kylecorry.andromeda.alerts.toast
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FeatureState
import com.kylecorry.trail_sense.shared.permissions.RequestRemoveBatteryRestrictionCommand
import com.kylecorry.trail_sense.shared.permissions.requestNotifications
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolService
import com.kylecorry.trail_sense.tools.tools.infrastructure.getFeatureState

fun Fragment.enableWeatherMonitor(weatherMonitorService: ToolService) {
    requestNotifications {
        inBackground {
            weatherMonitorService.enable()
            RequestRemoveBatteryRestrictionCommand(this@enableWeatherMonitor).execute()
        }
    }
}

fun Fragment.toggleWeatherMonitor(weatherMonitorService: ToolService?) {
    if (weatherMonitorService == null) {
        toast(getString(R.string.weather_monitoring_disabled))
        return
    }
    when (weatherMonitorService.getFeatureState()) {
        FeatureState.On -> inBackground { weatherMonitorService.disable() }
        FeatureState.Off -> enableWeatherMonitor(weatherMonitorService)
        FeatureState.Unavailable -> toast(getString(R.string.weather_monitoring_disabled))
    }
}

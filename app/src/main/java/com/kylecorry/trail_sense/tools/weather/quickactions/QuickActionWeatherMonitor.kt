package com.kylecorry.trail_sense.tools.weather.quickactions

import com.kylecorry.trail_sense.shared.quickactions.QuickActionButtonView
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.navigateWithAnimation
import com.kylecorry.trail_sense.shared.quickactions.ToolServiceQuickAction
import com.kylecorry.trail_sense.tools.weather.WeatherToolRegistration
import com.kylecorry.trail_sense.tools.weather.ui.toggleWeatherMonitor

class QuickActionWeatherMonitor(
    btn: QuickActionButtonView,
    fragment: Fragment
) : ToolServiceQuickAction(
    btn,
    fragment,
    WeatherToolRegistration.SERVICE_WEATHER_MONITOR,
    WeatherToolRegistration.BROADCAST_WEATHER_MONITOR_STATE_CHANGED,
    hideWhenUnavailable = false
) {

    override fun onCreate() {
        super.onCreate()
        setIcon(R.drawable.ic_weather)
    }

    override fun onLongClick(): Boolean {
        super.onLongClick()
        fragment.findNavController().navigateWithAnimation(R.id.action_weather)
        return true
    }

    override fun onClick() {
        super.onClick()
        fragment.toggleWeatherMonitor(service)
    }
}

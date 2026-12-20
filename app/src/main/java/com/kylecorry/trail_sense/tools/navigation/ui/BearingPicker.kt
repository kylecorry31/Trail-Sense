package com.kylecorry.trail_sense.tools.navigation.ui

import android.content.Context
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.sol.units.Bearing
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.views.BearingInputView

object BearingPicker {

    /**
     * @param useTrueNorth the north reference of the returned bearing
     * @param declination the declination in degrees at the current location
     */
    fun pickBearing(
        context: Context,
        lifecycleOwner: LifecycleOwner,
        useTrueNorth: Boolean,
        declination: Float,
        onPick: (bearing: Float) -> Unit
    ) {
        val input = BearingInputView(context)
        input.trueNorth = useTrueNorth
        input.bearing = null
        val padding = Resources.dp(context, 16f).toInt()
        val container = FrameLayout(context)
        container.setPadding(padding, 0, padding, 0)
        container.addView(input, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        val sensorObserver = object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) = input.start()
            override fun onPause(owner: LifecycleOwner) = input.stop()
        }
        lifecycleOwner.lifecycle.addObserver(sensorObserver)

        Alerts.dialog(context, context.getString(R.string.bearing), contentView = container) { cancelled ->
            lifecycleOwner.lifecycle.removeObserver(sensorObserver)
            input.stop()
            val bearing = input.bearing
            if (!cancelled && bearing != null) {
                onPick(toReference(bearing, input.trueNorth, useTrueNorth, declination))
            }
        }
    }

    private fun toReference(bearing: Float, isTrueNorth: Boolean, useTrueNorth: Boolean, declination: Float): Float {
        if (isTrueNorth == useTrueNorth) {
            return bearing
        }
        val adjustment = if (useTrueNorth) declination else -declination
        return Bearing.from(bearing).withDeclination(adjustment).value
    }
}

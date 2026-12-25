package com.kylecorry.trail_sense.tools.astronomy.ui.sky

import android.content.Context
import com.kylecorry.sol.science.astronomy.units.CelestialObservation
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyEvent
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.SkyEvent
import com.kylecorry.trail_sense.tools.astronomy.ui.format.EclipseFormatter

class SkyFormatter(private val context: Context) {

    private val formatter = FormatService.getInstance(context)

    /**
     * @param position the position in the user's north reference
     */
    fun formatPosition(position: CelestialObservation): String {
        return formatter.join(
            formatter.formatDegrees(position.altitude.coerceAtLeast(0f)),
            formatter.formatDirection(position.azimuth.direction),
            separator = FormatService.Separator.Space
        )
    }

    fun formatBelowHorizon(position: CelestialObservation): String {
        return context.getString(R.string.degrees_below_horizon, formatter.formatDegrees(-position.altitude))
    }

    fun formatType(type: AstronomyEvent): String {
        return context.getString(
            when (type) {
                AstronomyEvent.FullMoon -> R.string.full_moon
                AstronomyEvent.NewMoon -> R.string.new_moon
                AstronomyEvent.QuarterMoon -> R.string.quarter_moon
                AstronomyEvent.MeteorShower -> R.string.meteor_shower
                AstronomyEvent.LunarEclipse -> R.string.lunar_eclipse
                AstronomyEvent.Supermoon -> R.string.supermoon
                AstronomyEvent.SolarEclipse -> R.string.solar_eclipse
            }
        )
    }

    /**
     * @return the rate of a meteor shower or the type of an eclipse, or null for other events
     */
    fun formatViewing(event: SkyEvent): String? {
        return when {
            event.eclipse != null -> EclipseFormatter.type(context, event.eclipse).toString()
            event.shower != null -> context.getString(R.string.meteors_per_hour, event.shower.rate)
            else -> null
        }
    }
}

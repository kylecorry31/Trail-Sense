package com.kylecorry.trail_sense.tools.astronomy.ui.sky

import android.content.Context
import android.graphics.Bitmap
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyEvent
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyService
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.Sky
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.SkyEvent
import com.kylecorry.trail_sense.tools.astronomy.ui.LunarEclipseImageMapper
import com.kylecorry.trail_sense.tools.astronomy.ui.MoonPhaseImageMapper
import com.kylecorry.trail_sense.tools.astronomy.ui.SolarEclipseImageMapper
import java.time.Instant
import java.time.ZonedDateTime

class SkyImageFactory(context: Context) {

    private val astronomy = AstronomyService()
    private val moonPhases = MoonPhaseImageMapper(context)
    private val lunarEclipses = LunarEclipseImageMapper(context)
    private val solarEclipses = SolarEclipseImageMapper(context)
    private val size = Resources.dp(context, 24f).toInt()

    fun getSky(sky: Sky, time: Instant): SkyImages {
        val dateTime = time.toZonedDateTime()
        val eclipse = sky.getEclipse(time)?.type
        return SkyImages(
            if (eclipse == AstronomyEvent.LunarEclipse) {
                getLunarEclipse(sky.location, dateTime)
            } else {
                getMoon(sky.location, dateTime)
            },
            astronomy.getMoonPhase(dateTime).illumination,
            if (eclipse == AstronomyEvent.SolarEclipse) getSolarEclipse(sky.location, dateTime) else null
        )
    }

    /**
     * @return the image or null if it is a meteor shower
     */
    fun getEvent(location: Coordinate, event: SkyEvent): Bitmap? {
        return when (event.type) {
            AstronomyEvent.MeteorShower -> null
            AstronomyEvent.LunarEclipse -> getLunarEclipse(location, event.peak)
            AstronomyEvent.SolarEclipse -> getSolarEclipse(location, event.peak)
            else -> getMoon(location, event.peak)
        }
    }

    private fun getMoon(location: Coordinate, time: ZonedDateTime): Bitmap {
        val phase = astronomy.getMoonPhase(time)
        return moonPhases.getPhaseImage(phase.phaseAngle, size, size, astronomy.getMoonTilt(location, time))
    }

    private fun getLunarEclipse(location: Coordinate, time: ZonedDateTime): Bitmap {
        return lunarEclipses.getEclipseImage(
            astronomy.getMoonPosition(location, time),
            astronomy.getLunarEclipseShadow(location, time),
            size,
            size,
            astronomy.getMoonTilt(location, time)
        )
    }

    private fun getSolarEclipse(location: Coordinate, time: ZonedDateTime): Bitmap {
        val obscuration = astronomy.getSolarEclipseObscuration(location, time) ?: 0f
        return solarEclipses.getEclipseImage(
            astronomy.getSunPosition(location, time),
            astronomy.getMoonPosition(location, time),
            obscuration >= 1,
            size,
            size
        )
    }
}

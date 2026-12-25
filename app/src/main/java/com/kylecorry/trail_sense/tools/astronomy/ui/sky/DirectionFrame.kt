package com.kylecorry.trail_sense.tools.astronomy.ui.sky

import com.kylecorry.andromeda.core.ui.Colors
import com.kylecorry.sol.science.astronomy.Astronomy
import com.kylecorry.sol.science.astronomy.meteors.MeteorShower
import com.kylecorry.sol.science.astronomy.stars.STAR_CATALOG
import com.kylecorry.sol.science.astronomy.units.CelestialObservation
import com.kylecorry.trail_sense.shared.declination.DeclinationUtils
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.Sky
import java.time.Instant
import kotlin.math.abs

class DirectionFrame(
    val sky: Sky,
    val time: Instant,
    private val declination: Float,
    val showAtmosphere: Boolean
) {
    val sunPath = sky.getSunPath(time).map(::toDisplayed)
    val moonPath = sky.getMoonPath(time).map(::toDisplayed)
    val stars = if (sky.sun.getPosition(time).altitude <= STARS_SUN_ALTITUDE) {
        sky.stars.getPositions(time).map(::toDisplayed)
    } else {
        emptyList()
    }
    val starColors = if (stars.isEmpty()) emptyList() else catalogColors

    val highestAltitude = (90 + HIGHEST_DECLINATION - abs(sky.location.latitude.toFloat())).coerceIn(60f, 90f)

    fun getRadiant(shower: MeteorShower): CelestialObservation {
        return toDisplayed(Astronomy.getMeteorShowerPosition(shower, sky.location, time))
    }

    fun toDisplayed(position: CelestialObservation): CelestialObservation {
        return position.copy(azimuth = DeclinationUtils.fromTrueNorthBearing(position.azimuth, declination))
    }

    companion object {
        const val STARS_SUN_ALTITUDE = -3f

        // WHY: The moon can be farther north or south than the sun
        private const val HIGHEST_DECLINATION = 28.7f
        private val catalogColors by lazy {
            STAR_CATALOG.map { Colors.fromColorTemperature(Astronomy.getColorTemperature(it)) }
        }
    }
}

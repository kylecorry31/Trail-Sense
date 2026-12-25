package com.kylecorry.trail_sense.tools.astronomy.domain.sky

import com.kylecorry.sol.science.astronomy.meteors.MeteorShowerPeak
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyEvent
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyService
import com.kylecorry.trail_sense.tools.astronomy.domain.Eclipse
import java.time.LocalDate

class SkyEventFinder(private val astronomy: AstronomyService = AstronomyService()) {

    fun getEvents(location: Coordinate, date: LocalDate): List<SkyEvent> {
        return listOfNotNull(
            astronomy.getMeteorShower(location, date)?.let { getEvent(location, it) },
            astronomy.getLunarEclipse(location, date)?.let { getEvent(location, it, AstronomyEvent.LunarEclipse) },
            astronomy.getSolarEclipse(location, date)?.let { getEvent(location, it, AstronomyEvent.SolarEclipse) }
        ).sortedBy { it.peak }
    }

    private fun getEvent(location: Coordinate, shower: MeteorShowerPeak): SkyEvent {
        return SkyEvent(
            AstronomyEvent.MeteorShower,
            shower.start,
            shower.peak,
            shower.end,
            astronomy.getMeteorShowerPeakPosition(shower, location),
            shower = shower.shower
        )
    }

    private fun getEvent(location: Coordinate, eclipse: Eclipse, type: AstronomyEvent): SkyEvent {
        val position = if (type == AstronomyEvent.LunarEclipse) {
            astronomy.getMoonPosition(location, eclipse.peak)
        } else {
            astronomy.getSunPosition(location, eclipse.peak)
        }
        return SkyEvent(
            type,
            eclipse.start,
            eclipse.peak,
            eclipse.end,
            position,
            eclipse = eclipse
        )
    }
}

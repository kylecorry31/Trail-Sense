package com.kylecorry.trail_sense.tools.astronomy.domain.sky

import com.kylecorry.sol.science.astronomy.CelestialTrack
import com.kylecorry.sol.science.astronomy.SunTimesMode
import com.kylecorry.sol.science.astronomy.stars.StarField
import com.kylecorry.sol.science.astronomy.units.CelestialObservation
import com.kylecorry.sol.time.Time.duration
import com.kylecorry.sol.time.Time.middle
import com.kylecorry.sol.time.Time.rangeAround
import com.kylecorry.sol.time.Time.toInstantRange
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyTransition
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.math.abs

/**
 * @param start the start of the day before the date
 * @param end the end of the day after the date
 */
class Sky(
    val location: Coordinate,
    val date: LocalDate,
    val start: Instant,
    val end: Instant,
    val sun: CelestialTrack,
    val moon: CelestialTrack,
    private val sunCrossings: Map<SunTimesMode, HorizonCrossings>,
    val moonCrossings: HorizonCrossings,
    val stars: StarField,
    val planets: List<SkyPlanet>,
    val sunDay: SunDay,
    val moonDay: MoonDay,
    val events: List<SkyEvent>,
    val eventsOnDate: List<SkyEvent>
) {

    val isSunHighestInNorth = sun.getPath(date.toInstantRange())
        .maxBy { it.altitude }
        .let { abs(it.azimuth.value - 180) > 90 }

    fun covers(start: Instant, end: Instant): Boolean {
        return start >= this.start && end <= this.end
    }

    fun getEclipse(time: Instant): SkyEvent? {
        return events.firstOrNull { it.eclipse != null && time in it }
    }

    fun getSunCrossings(mode: SunTimesMode): HorizonCrossings {
        return sunCrossings.getValue(mode)
    }

    fun getLightStage(time: Instant): LightStage {
        return when {
            getSunCrossings(SunTimesMode.Actual).isUp(time) -> LightStage.Daylight
            getSunCrossings(SunTimesMode.Civil).isUp(time) -> LightStage.CivilTwilight
            getSunCrossings(SunTimesMode.Nautical).isUp(time) -> LightStage.NauticalTwilight
            getSunCrossings(SunTimesMode.Astronomical).isUp(time) -> LightStage.AstronomicalTwilight
            else -> LightStage.Darkness
        }
    }

    /**
     * @return the next start or end of civil twilight, or null if there isn't one before the next sunrise
     */
    fun getNextCivilTwilight(time: Instant): HorizonCrossing? {
        val sunrise = getSunCrossings(SunTimesMode.Actual).crossings
            .firstOrNull { it.time > time && it.transition == AstronomyTransition.Rise }
        return getSunCrossings(SunTimesMode.Civil).getNext(time)
            ?.takeIf { sunrise == null || it.time < sunrise.time }
    }

    /**
     * @return the positions over the day around the time the sun is up, including when it is below the horizon
     */
    fun getSunPath(time: Instant): List<CelestialObservation> {
        return getPath(sun, getSunCrossings(SunTimesMode.Actual), time, SOLAR_DAY)
    }

    /**
     * @return the positions over the day around the time the moon is up, including when it is below the horizon
     */
    fun getMoonPath(time: Instant): List<CelestialObservation> {
        return getPath(moon, moonCrossings, time, LUNAR_DAY)
    }

    private fun getPath(
        track: CelestialTrack,
        crossings: HorizonCrossings,
        time: Instant,
        day: Duration
    ): List<CelestialObservation> {
        val halfDay = day.dividedBy(2)
        val center = crossings.getPeriodNear(time)?.takeIf { it.duration() < day }?.middle() ?: time
        return track.getClosedPath(center.coerceIn(start + halfDay, end - halfDay).rangeAround(day))
    }

    companion object {
        private val SOLAR_DAY = Duration.ofDays(1)
        private val LUNAR_DAY = Duration.ofMinutes(24 * 60 + 50)
    }
}

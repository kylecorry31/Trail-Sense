package com.kylecorry.trail_sense.tools.astronomy.domain.sky

import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.sol.science.astronomy.Astronomy
import com.kylecorry.sol.science.astronomy.CelestialTrack
import com.kylecorry.sol.science.astronomy.RiseSetTransitTimes
import com.kylecorry.sol.science.astronomy.SunTimesMode
import com.kylecorry.sol.science.astronomy.locators.Planet
import com.kylecorry.sol.science.astronomy.stars.STAR_CATALOG
import com.kylecorry.sol.science.astronomy.stars.StarField
import com.kylecorry.sol.science.astronomy.units.CelestialObservation
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyService
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyTransition
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime

class SkyCalculator(private val astronomy: AstronomyService = AstronomyService()) {

    private val eventFinder = SkyEventFinder(astronomy)

    suspend fun getSky(location: Coordinate, date: LocalDate, includeStarField: Boolean = true): Sky = onDefault {
        val startOfDay = date.atStartOfDay().toZonedDateTime()
        val start = startOfDay.minusDays(1)
        val end = startOfDay.plusDays(2)

        val sun = getTrack(start, end, SUN_INTERVAL) { astronomy.getSunPosition(location, it) }
        val moon = getTrack(start, end, MOON_AND_PLANET_INTERVAL) { astronomy.getMoonPosition(location, it) }

        val dates = (-1L..1L).map { date.plusDays(it) }
        val sunDay = getSunDay(location, date)
        val moonDay = getMoonDay(location, date)
        val sunCrossings = SUN_ALTITUDES.mapValues { (mode, minimumAltitude) ->
            currentCoroutineContext().ensureActive()
            val times = dates.map {
                if (it == date) sunDay.times.getValue(mode) else astronomy.getSunTimes(location, mode, it)
            }
            getCrossings(start, end, times) {
                sun.getPosition(start.toInstant()).altitude > minimumAltitude
            }
        }
        val moonTimes = dates.map { if (it == date) moonDay.times else astronomy.getMoonTimes(location, it) }
        val moonCrossings = getCrossings(start, end, moonTimes) {
            astronomy.isMoonUp(location, start)
        }

        val events = dates.associateWith {
            currentCoroutineContext().ensureActive()
            eventFinder.getEvents(location, it)
        }

        Sky(
            location,
            date,
            start.toInstant(),
            end.toInstant(),
            sun,
            moon,
            sunCrossings,
            moonCrossings,
            if (includeStarField) getStars(location, startOfDay) else StarField(location, start.toInstant(), emptyList()),
            if (includeStarField) getPlanets(location, start, end) else emptyList(),
            sunDay,
            moonDay,
            events.values.flatten().distinctBy { it.type to it.peak }.sortedBy { it.peak },
            events.getValue(date)
        )
    }

    private suspend fun getTrack(
        start: ZonedDateTime,
        end: ZonedDateTime,
        interval: Duration,
        getPosition: (ZonedDateTime) -> CelestialObservation
    ): CelestialTrack {
        val positions = mutableListOf<CelestialObservation>()
        var time = start
        while (time <= end) {
            currentCoroutineContext().ensureActive()
            positions.add(getPosition(time))
            time = time.plus(interval)
        }
        return CelestialTrack(start.toInstant(), interval, positions)
    }

    private fun getCrossings(
        start: ZonedDateTime,
        end: ZonedDateTime,
        times: List<RiseSetTransitTimes>,
        isUpAtStart: () -> Boolean
    ): HorizonCrossings {
        val crossings = times.flatMap {
            listOfNotNull(
                it.rise?.let { rise -> HorizonCrossing(rise.toInstant(), AstronomyTransition.Rise) },
                it.set?.let { set -> HorizonCrossing(set.toInstant(), AstronomyTransition.Set) }
            )
        }.sortedBy { it.time }
        val isUp = crossings.firstOrNull()?.let { it.transition == AstronomyTransition.Set } ?: isUpAtStart()
        return HorizonCrossings(start.toInstant(), end.toInstant(), crossings, isUp)
    }

    private fun getStars(location: Coordinate, time: ZonedDateTime): StarField {
        return StarField(
            location,
            time.toInstant(),
            STAR_CATALOG.map { Astronomy.getStarPosition(it, time, location) }
        )
    }

    private suspend fun getPlanets(location: Coordinate, start: ZonedDateTime, end: ZonedDateTime): List<SkyPlanet> {
        return PLANETS.map { planet ->
            val getPosition = { time: ZonedDateTime ->
                Astronomy.getPlanetPosition(planet, time, location, withRefraction = true)
            }
            SkyPlanet(
                planet,
                getTrack(start, end, MOON_AND_PLANET_INTERVAL, getPosition),
                getPosition(start).visualMagnitude ?: 0f
            )
        }
    }

    private fun getSunDay(location: Coordinate, date: LocalDate): SunDay {
        val times = SunTimesMode.entries.associateWith { astronomy.getSunTimes(location, it, date) }
        val actual = times.getValue(SunTimesMode.Actual)
        val getPosition = { time: ZonedDateTime -> astronomy.getSunPosition(location, time) }
        return SunDay(
            times,
            actual.rise?.let(getPosition),
            actual.set?.let(getPosition),
            actual.transit?.let(getPosition),
            SunTimesMode.entries.associateWith { astronomy.getLengthOfDay(location, it, date) },
            astronomy.getSeason(location, date)
        )
    }

    private fun getMoonDay(location: Coordinate, date: LocalDate): MoonDay {
        val times = astronomy.getMoonTimes(location, date)
        val getPosition = { time: ZonedDateTime -> astronomy.getMoonPosition(location, time) }
        return MoonDay(
            times,
            times.rise?.let(getPosition),
            times.set?.let(getPosition),
            times.transit?.let(getPosition),
            astronomy.isSuperMoon(date)
        )
    }

    companion object {
        private val PLANETS = listOf(Planet.Venus, Planet.Jupiter, Planet.Mars, Planet.Saturn)
        private val SUN_INTERVAL = Duration.ofMinutes(10)
        private val MOON_AND_PLANET_INTERVAL = Duration.ofMinutes(20)
        private val SUN_ALTITUDES = mapOf(
            SunTimesMode.Actual to AstronomyService.SUN_MIN_ALTITUDE_ACTUAL,
            SunTimesMode.Civil to AstronomyService.SUN_MIN_ALTITUDE_CIVIL,
            SunTimesMode.Nautical to AstronomyService.SUN_MIN_ALTITUDE_NAUTICAL,
            SunTimesMode.Astronomical to AstronomyService.SUN_MIN_ALTITUDE_ASTRONOMICAL
        )
    }
}

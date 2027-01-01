package com.kylecorry.trail_sense.tools.astronomy.domain

import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.math.optimization.GoldenSearchExtremaFinder
import com.kylecorry.sol.science.astronomy.Astronomy
import com.kylecorry.sol.science.astronomy.RiseSetTransitTimes
import com.kylecorry.sol.science.astronomy.SunTimesMode
import com.kylecorry.sol.science.astronomy.eclipse.EclipseType
import com.kylecorry.sol.science.astronomy.eclipse.LunarEclipseShadow
import com.kylecorry.sol.science.astronomy.locators.Planet
import com.kylecorry.sol.science.astronomy.meteors.MeteorShower
import com.kylecorry.sol.science.astronomy.meteors.MeteorShowerPeak
import com.kylecorry.sol.science.astronomy.moon.MoonPhase
import com.kylecorry.sol.science.astronomy.moon.MoonTruePhase
import com.kylecorry.sol.science.astronomy.stars.CONSTELLATIONS
import com.kylecorry.sol.science.astronomy.stars.Constellation
import com.kylecorry.sol.science.astronomy.stars.STAR_CATALOG
import com.kylecorry.sol.science.astronomy.stars.Star
import com.kylecorry.sol.science.astronomy.units.CelestialObservation
import com.kylecorry.sol.science.shared.Season
import com.kylecorry.sol.time.Time
import com.kylecorry.sol.time.Time.atStartOfDay
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.sol.units.Bearing
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Reading
import kotlinx.coroutines.ensureActive
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.roundToInt

class AstronomyService(private val clock: Clock = Clock.systemDefaultZone()) {

    fun getCurrentMoonPhase(): MoonPhase {
        return getMoonPhase(ZonedDateTime.now(clock))
    }

    fun getMoonPhase(date: LocalDate): MoonPhase {
        val time = date.atTime(12, 0).toZonedDateTime()
        return getMoonPhase(time)
    }

    fun getMoonPhase(time: ZonedDateTime): MoonPhase {
        return Astronomy.getMoonPhase(time)
    }

    fun isSuperMoon(date: LocalDate): Boolean {
        val time = date.atTime(12, 0).toZonedDateTime()
        return Astronomy.isSuperMoon(time)
    }

    fun getMoonTimes(location: Coordinate, date: LocalDate): RiseSetTransitTimes {
        return Astronomy.getMoonEvents(
            date.atStartOfDay().toZonedDateTime(),
            location
        )
    }

    fun getCenteredMoonAltitudes(
        location: Coordinate,
        time: ZonedDateTime
    ): List<Reading<Float>> {
        val startTime = time.minusHours(12)
        val endTime = time.plusHours(12)
        return Time.getReadings(
            startTime,
            endTime,
            altitudeGranularity
        ) {
            getMoonPosition(location, it).altitude
        }
    }

    fun getMoonAltitudes(location: Coordinate, date: LocalDate): List<Reading<Float>> {
        return Time.getReadings(
            date,
            ZoneId.systemDefault(),
            altitudeGranularity
        ) {
            getMoonPosition(location, it).altitude
        }
    }

    fun getMoonPosition(
        location: Coordinate,
        time: ZonedDateTime = ZonedDateTime.now(),
        withRefraction: Boolean = true
    ): CelestialObservation {
        return Astronomy.getMoonPosition(time, location, withRefraction, withParallax = true)
    }

    fun isMoonUp(location: Coordinate, time: ZonedDateTime = ZonedDateTime.now(clock)): Boolean {
        return Astronomy.isMoonUp(
            time,
            location,
            withRefraction = true,
            withParallax = true
        )
    }

    fun getMoonAboveHorizonTimes(location: Coordinate, time: ZonedDateTime): Range<ZonedDateTime>? {
        return Astronomy.getMoonAboveHorizonTimes(
            location,
            time
        )
    }

    fun getMoonTilt(
        location: Coordinate,
        time: ZonedDateTime = ZonedDateTime.now(),
        useNearestTransit: Boolean = false
    ): MoonTilt {
        val timeToUse = if (useNearestTransit) {
            getMoonTimes(location, time.toLocalDate()).transit ?: getMoonTimes(
                location,
                time.toLocalDate().minusDays(1)
            ).transit ?: time.toLocalDate().atStartOfDay().toZonedDateTime()
        } else {
            time
        }

        val parallacticAngle = Astronomy.getMoonParallacticAngle(timeToUse, location)
        val brightLimbAngleFromNorth = Astronomy.getMoonPositionAngleOfBrightLimb(timeToUse)
        return MoonTilt(parallacticAngle, brightLimbAngleFromNorth)
    }

    fun getSunTimes(
        location: Coordinate,
        sunTimesMode: SunTimesMode,
        date: LocalDate
    ): RiseSetTransitTimes {
        return Astronomy.getSunEvents(
            date.atStartOfDay().toZonedDateTime(),
            location,
            sunTimesMode
        )
    }

    fun getLengthOfDay(
        location: Coordinate,
        sunTimesMode: SunTimesMode,
        date: LocalDate
    ): Duration {
        return Astronomy.getDaylightLength(
            date.atStartOfDay().toZonedDateTime(),
            location,
            sunTimesMode
        )
    }

    fun getTodaySunTimes(location: Coordinate, sunTimesMode: SunTimesMode): RiseSetTransitTimes {
        return getSunTimes(location, sunTimesMode, LocalDate.now(clock))
    }

    fun getTomorrowSunTimes(location: Coordinate, sunTimesMode: SunTimesMode): RiseSetTransitTimes {
        return getSunTimes(location, sunTimesMode, LocalDate.now(clock).plusDays(1))
    }

    fun getSunAltitudes(location: Coordinate, date: LocalDate): List<Reading<Float>> {
        return Time.getReadings(
            date,
            ZoneId.systemDefault(),
            altitudeGranularity
        ) {
            getSunPosition(location, it).altitude
        }
    }

    fun getCenteredSunAltitudes(
        location: Coordinate,
        time: ZonedDateTime
    ): List<Reading<Float>> {
        val startTime = time.minusHours(12)
        val endTime = time.plusHours(12)
        return Time.getReadings(
            startTime,
            endTime,
            altitudeGranularity
        ) {
            getSunPosition(location, it).altitude
        }
    }

    fun getNextSunset(
        location: Coordinate,
        sunTimesMode: SunTimesMode,
        time: ZonedDateTime = ZonedDateTime.now(clock)
    ): LocalDateTime? {
        return Astronomy.getNextSunset(time, location, sunTimesMode)
            ?.toLocalDateTime()
    }

    fun getNextSunrise(
        location: Coordinate,
        sunTimesMode: SunTimesMode,
        time: ZonedDateTime = ZonedDateTime.now(clock)
    ): LocalDateTime? {
        return Astronomy.getNextSunrise(time, location, sunTimesMode)
            ?.toLocalDateTime()
    }

    fun isSunUp(location: Coordinate, time: ZonedDateTime = ZonedDateTime.now(clock)): Boolean {
        return Astronomy.isSunUp(time, location, true)
    }

    fun getSunPosition(
        location: Coordinate,
        time: ZonedDateTime = ZonedDateTime.now(),
        withRefraction: Boolean = true
    ): CelestialObservation {
        return Astronomy.getSunPosition(time, location, withRefraction)
    }

    fun getSunAboveHorizonTimes(location: Coordinate, time: ZonedDateTime): Range<ZonedDateTime>? {
        return Astronomy.getSunAboveHorizonTimes(location, time)
    }

    fun getMeteorShower(
        location: Coordinate,
        date: LocalDate = LocalDate.now()
    ): MeteorShowerPeak? {
        val today = date.atTime(12, 0).toZonedDateTime()
        return Astronomy.getMeteorShower(location, today)
            ?: Astronomy.getMeteorShower(location, today.plusDays(1))
    }

    fun getMeteorShowerRate(peak: MeteorShowerPeak, location: Coordinate): Int {
        return Astronomy.getMeteorShowerRate(peak.shower, location, peak.peak).roundToInt()
    }

    fun getMeteorShowerPeakPosition(peak: MeteorShowerPeak, location: Coordinate): CelestialObservation {
        return Astronomy.getMeteorShowerPosition(
            peak.shower,
            location,
            peak.peak.toInstant()
        )
    }

    fun getSeason(location: Coordinate, date: LocalDate = LocalDate.now()): Season {
        return Astronomy.getSeason(
            location,
            date.atStartOfDay(ZoneId.systemDefault())
        )
    }

    fun getLunarEclipse(
        location: Coordinate,
        date: LocalDate = LocalDate.now()
    ): Eclipse? {
        return getEclipse(location, date, EclipseType.PartialLunar) {
            getMoonPosition(location, it).altitude
        }
    }

    /**
     * Gets the first lunar eclipse which ends after a time, from anywhere on Earth.
     */
    fun getNextLunarEclipseWindow(time: ZonedDateTime): LunarEclipseWindow? {
        // WHY: An eclipse is cut short where the moon rises or sets during it, but one of these always sees all of it
        val locations = listOf(0.0, 90.0, 180.0, -90.0).map { Coordinate(0.0, it) }
        val eclipses = locations.mapNotNull { Astronomy.getNextEclipse(time, it, EclipseType.PartialLunar) }
        val first = eclipses.minByOrNull { it.start } ?: return null
        val end = eclipses.filter { it.start <= first.end }.maxOf { it.end }
        return LunarEclipseWindow(first.start.toZonedDateTime(), end.toZonedDateTime(), first.obscuration)
    }

    fun getLunarEclipseShadow(location: Coordinate, time: ZonedDateTime = ZonedDateTime.now()): LunarEclipseShadow {
        return Astronomy.getLunarEclipseShadow(time, location, withRefraction = true, withParallax = true)
    }

    fun getSolarEclipse(
        location: Coordinate,
        date: LocalDate = LocalDate.now()
    ): Eclipse? {
        return getEclipse(location, date, EclipseType.Solar, 1) {
            getSunPosition(location, it).altitude
        }
    }

    fun getSolarEclipseObscuration(
        location: Coordinate,
        time: ZonedDateTime = ZonedDateTime.now()
    ): Float? {
        return Astronomy.getEclipseObscuration(time, location, EclipseType.Solar)
    }

    fun getPeakSolarEclipseObscuration(
        location: Coordinate,
        time: ZonedDateTime = ZonedDateTime.now()
    ): Float? {
        val hoursToMinutes = 60.0
        val toleranceMinutes = 5.0
        val startTime = 6
        val endTime = 20

        val optimizer = GoldenSearchExtremaFinder(hoursToMinutes, toleranceMinutes)
        return optimizer.find(Range(startTime * hoursToMinutes, endTime * hoursToMinutes)) {
            val newTime = time.atStartOfDay().plus(Time.hours(it / hoursToMinutes))
            getSolarEclipseObscuration(location, newTime)?.toDouble() ?: 0.0
        }.firstOrNull { it.isHigh }?.point?.y
    }

    fun getVisibleStars(
        location: Coordinate,
        time: ZonedDateTime = ZonedDateTime.now(),
        thresholdElevation: Float? = 0f,
        maxMagnitude: Float? = 4.0f,
        limitingMagnitude: Float = Astronomy.getLimitingMagnitude(location, time)
    ): List<Pair<Star, Pair<Bearing, Float>>> {
        if (isSunUp(location, time)) {
            return emptyList()
        }

        val cutoff = minOf(maxMagnitude ?: limitingMagnitude, limitingMagnitude)
        return STAR_CATALOG.filter { it.magnitude <= cutoff }.mapNotNull {
            val position = getStarPosition(it, location, time)
            if (!isVisible(position, thresholdElevation, limitingMagnitude)) return@mapNotNull null
            it to (position.azimuth to position.altitude)
        }
    }

    private fun isVisible(position: CelestialObservation, threshold: Float?, limit: Float): Boolean {
        if (threshold != null && position.altitude <= threshold) return false
        val magnitude = position.visualMagnitude ?: return true
        val adjusted = if (position.altitude <= 0f) limit else Astronomy.adjustLimitingMagnitude(limit, position.altitude)
        return magnitude <= adjusted
    }

    fun getConstellationsForStar(star: Star): List<Constellation> {
        return CONSTELLATIONS.filter { it.allStarIds.contains(star.hipDesignation) }
    }

    fun getStarPosition(
        star: Star,
        location: Coordinate,
        time: ZonedDateTime = ZonedDateTime.now()
    ): CelestialObservation {
        return Astronomy.getStarPosition(star, time, location, true)
    }

    fun getVisiblePlanets(
        location: Coordinate,
        time: ZonedDateTime = ZonedDateTime.now(),
        thresholdElevation: Float? = 0f,
        includeDimPlanets: Boolean = false,
        limitingMagnitude: Float = Astronomy.getLimitingMagnitude(location, time)
    ): List<Pair<Planet, CelestialObservation>> {
        if (isSunUp(location, time)) {
            return emptyList()
        }

        val planetsToConsider = buildList {
            add(Planet.Venus)
            add(Planet.Mars)
            add(Planet.Jupiter)
            add(Planet.Saturn)
            if (includeDimPlanets) {
                add(Planet.Mercury)
                add(Planet.Uranus)
                add(Planet.Neptune)
            }
        }

        return planetsToConsider.map {
            it to Astronomy.getPlanetPosition(it, time, location, withRefraction = true)
        }.filter { isVisible(it.second, thresholdElevation, limitingMagnitude) }
    }

    fun getVisibleMeteorShowers(
        location: Coordinate,
        time: ZonedDateTime = ZonedDateTime.now(),
        thresholdElevation: Float? = -10f
    ): List<Pair<MeteorShower, CelestialObservation>> {
        if (isSunUp(location, time)) {
            return emptyList()
        }

        val showers = Astronomy.getActiveMeteorShowers(location, time)

        return showers
            .filter {
                Duration.between(time, it.peak)
                    .abs() <= Duration.ofDays(it.shower.activeDays.toLong() / 3)
            }
            .map { shower ->
                shower.shower to Astronomy.getMeteorShowerPosition(
                    shower.shower,
                    location,
                    time.toInstant()
                )
            }.filter { thresholdElevation == null || it.second.altitude > thresholdElevation }
    }

    private fun getEclipse(
        location: Coordinate,
        date: LocalDate,
        eclipseType: EclipseType,
        days: Long = 2,
        getPeakAltitude: (ZonedDateTime) -> Float
    ): Eclipse? {
        val nextEclipse = Astronomy.getNextEclipse(
            date.atStartOfDay(ZoneId.systemDefault()),
            location,
            eclipseType,
            Duration.ofDays(days)
        ) ?: return null

        val start = nextEclipse.start.toZonedDateTime()
        val end = nextEclipse.end.toZonedDateTime()
        val peak = nextEclipse.maximum.toZonedDateTime()

        if (start.toLocalDate() != date && end.toLocalDate() != date) {
            return null
        }

        return Eclipse(
            start,
            end,
            peak,
            nextEclipse.magnitude,
            nextEclipse.obscuration,
            getPeakAltitude(peak)
        )
    }

    suspend fun findNextEvent(
        event: AstronomyEvent,
        location: Coordinate,
        start: LocalDate = LocalDate.now(),
        maxSearch: Duration = Duration.ofDays(365 * 2L)
    ): LocalDate? = onDefault {
        var isInEvent = hasEvent(event, location, start)
        var date = start.plusDays(1)
        val end = start.plusDays(maxSearch.toDays())
        while (date <= end) {
            ensureActive()
            val isEventDay = hasEvent(event, location, date)
            if (isEventDay && !isInEvent) {
                return@onDefault date
            }
            isInEvent = isEventDay
            date = date.plusDays(1)
        }
        return@onDefault null
    }

    private fun hasEvent(event: AstronomyEvent, location: Coordinate, date: LocalDate): Boolean {
        return when (event) {
            AstronomyEvent.FullMoon -> getMoonPhase(date).phase == MoonTruePhase.Full
            AstronomyEvent.NewMoon -> getMoonPhase(date).phase == MoonTruePhase.New
            AstronomyEvent.QuarterMoon -> getMoonPhase(date).phase in listOf(
                MoonTruePhase.FirstQuarter,
                MoonTruePhase.ThirdQuarter
            )

            AstronomyEvent.MeteorShower -> getMeteorShower(location, date)?.peak?.toLocalDate() == date
            AstronomyEvent.LunarEclipse -> getLunarEclipse(location, date) != null
            AstronomyEvent.Supermoon -> isSuperMoon(date)
            AstronomyEvent.SolarEclipse -> getSolarEclipse(location, date) != null
        }
    }

    companion object {
        private val altitudeGranularity = Duration.ofMinutes(10)
        const val SUN_MIN_ALTITUDE_ACTUAL = -0.8333f
        const val SUN_MIN_ALTITUDE_CIVIL = -6f
        const val SUN_MIN_ALTITUDE_NAUTICAL = -12f
        const val SUN_MIN_ALTITUDE_ASTRONOMICAL = -18f
    }
}

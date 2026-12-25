package com.kylecorry.trail_sense.tools.astronomy.domain.sky

import com.kylecorry.sol.math.trigonometry.Trigonometry
import com.kylecorry.sol.science.astronomy.Astronomy
import com.kylecorry.sol.science.astronomy.SunTimesMode
import com.kylecorry.sol.science.astronomy.stars.STAR_CATALOG
import com.kylecorry.sol.science.astronomy.units.CelestialObservation
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyService
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyTransition
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.TimeZone

internal class SkyCalculatorTest {

    private val zone = ZoneId.of("America/New_York")
    private lateinit var originalTimeZone: TimeZone
    private val calculator = SkyCalculator()
    private val astronomy = AstronomyService()

    @BeforeEach
    fun setup() {
        originalTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
    }

    @AfterEach
    fun tearDown() {
        TimeZone.setDefault(originalTimeZone)
    }

    @ParameterizedTest
    @CsvSource("42.36, -71.06", "0, -71.06", "-41.3, 174.8", "78.2, 15.6")
    fun starsTurnToTheirRealPositions(latitude: Double, longitude: Double) = runBlocking {
        val location = Coordinate(latitude, longitude)
        val sky = calculator.getSky(location, date)

        for (hours in listOf(-20L, 7L, 40L)) {
            val time = date.atStartOfDay(zone).plusHours(hours)
            val positions = sky.stars.getPositions(time.toInstant())
            STAR_CATALOG.zip(positions).forEach { (star, actual) ->
                val expected = Astronomy.getStarPosition(star, time, location)
                assertTrue(getSeparation(expected, actual) < 0.2f, "$expected $actual")
            }
        }
    }

    @ParameterizedTest
    @CsvSource("42.36, -71.06", "0, -71.06", "-41.3, 174.8", "78.2, 15.6")
    fun tracksMatchTheRealPositions(latitude: Double, longitude: Double) = runBlocking {
        val location = Coordinate(latitude, longitude)
        val sky = calculator.getSky(location, date)

        for (minutes in listOf(-1000L, 5L, 725L, 2555L)) {
            val time = date.atStartOfDay(zone).plusMinutes(minutes)
            val sun = astronomy.getSunPosition(location, time)
            val moon = astronomy.getMoonPosition(location, time)
            assertTrue(getSeparation(sun, sky.sun.getPosition(time.toInstant())) < 0.2f)
            assertTrue(getSeparation(moon, sky.moon.getPosition(time.toInstant())) < 0.2f)
        }
    }

    @Test
    fun planetsMatchTheRealPositions() = runBlocking {
        val sky = calculator.getSky(boston, date)
        val time = date.atStartOfDay(zone).plusMinutes(1265)

        assertEquals(4, sky.planets.size)
        for (planet in sky.planets) {
            val expected = Astronomy.getPlanetPosition(planet.planet, time, boston, withRefraction = true)
            val actual = planet.track.getPosition(time.toInstant())
            assertTrue(getSeparation(expected, actual) < 0.2f, planet.planet.name)
        }
    }

    @Test
    fun lightStagesFollowTheTwilights() = runBlocking {
        val sky = calculator.getSky(boston, date)
        val sunsets = SunTimesMode.entries.associateWith {
            requireNotNull(astronomy.getSunTimes(boston, it, date).set).plusMinutes(2)
        }

        assertStage(LightStage.Daylight, sky, sunsets.getValue(SunTimesMode.Actual).minusMinutes(4))
        assertStage(LightStage.CivilTwilight, sky, sunsets.getValue(SunTimesMode.Actual))
        assertStage(LightStage.NauticalTwilight, sky, sunsets.getValue(SunTimesMode.Civil))
        assertStage(LightStage.AstronomicalTwilight, sky, sunsets.getValue(SunTimesMode.Nautical))
        assertStage(LightStage.Darkness, sky, sunsets.getValue(SunTimesMode.Astronomical))
    }

    @ParameterizedTest
    @CsvSource(
        "42.36, -71.06, 2025-12-26T03:00, Rise, 2025-12-26T06:40",
        "42.36, -71.06, 2025-12-26T06:55, , ",
        "42.36, -71.06, 2025-12-26T12:00, Set, 2025-12-26T16:50",
        "42.36, -71.06, 2025-12-26T16:35, Set, 2025-12-26T16:50",
        "42.36, -71.06, 2025-12-26T21:00, Rise, 2025-12-27T06:41",
        "63.0, 24.94, 2025-06-21T12:00, , ",
        "63.0, 24.94, 2025-06-21T18:00, , ",
        "78.2, 15.6, 2025-06-21T12:00, , ",
        "78.2, 15.6, 2025-12-21T12:00, , ",
        "69.65, 18.96, 2025-12-21T00:00, Rise, 2025-12-21T03:31"
    )
    fun getsWhenCivilTwilightNextStartsOrEnds(
        latitude: Double,
        longitude: Double,
        time: LocalDateTime,
        transition: AstronomyTransition?,
        expected: LocalDateTime?
    ) = runBlocking {
        val sky = calculator.getSky(Coordinate(latitude, longitude), time.toLocalDate())

        val actual = sky.getNextCivilTwilight(time.atZone(zone).toInstant())

        assertEquals(transition, actual?.transition)
        if (expected != null) {
            val difference = Duration.between(expected.atZone(zone).toInstant(), actual?.time).abs()
            assertTrue(difference <= Duration.ofMinutes(3), "$expected ${actual?.time}")
        }
    }

    @Test
    fun theSunIsAlwaysUpDuringPolarDay() = runBlocking {
        val sky = calculator.getSky(svalbard, LocalDate.of(2025, 6, 21))
        val noon = ZonedDateTime.of(LocalDateTime.of(2025, 6, 21, 12, 0), zone)

        assertStage(LightStage.Daylight, sky, noon)
        assertStage(LightStage.Daylight, sky, noon.plusHours(12))
        assertNull(sky.getSunCrossings(SunTimesMode.Actual).getNext(noon.toInstant()))
        assertNull(sky.sunDay.setPosition)
    }

    @Test
    fun theSunIsNeverUpDuringPolarNight() = runBlocking {
        val sky = calculator.getSky(svalbard, LocalDate.of(2025, 12, 21))
        val crossings = sky.getSunCrossings(SunTimesMode.Actual)

        assertTrue(crossings.crossings.isEmpty())
        assertFalse(crossings.isUp(date.atTime(12, 0).atZone(zone).toInstant()))
    }

    @ParameterizedTest
    @CsvSource("42.36, -71.06, false", "-41.3, 174.8, true")
    fun knowsWhichSideTheSunIsHighestOn(latitude: Double, longitude: Double, isNorth: Boolean) = runBlocking {
        val sky = calculator.getSky(Coordinate(latitude, longitude), date)

        assertEquals(isNorth, sky.isSunHighestInNorth)
    }

    @Test
    fun theSunPathContinuesBelowTheHorizon() = runBlocking {
        val sky = calculator.getSky(boston, date)

        val path = sky.getSunPath(date.atTime(12, 0).atZone(zone).toInstant())

        assertTrue(path.first().altitude < -18)
        assertTrue(path.last().altitude < -18)
        assertEquals(24.2f, path.maxOf { it.altitude }, 1f)
    }

    @Test
    fun thePathsDoNotHaveGaps() = runBlocking {
        val sky = calculator.getSky(boston, date)
        for (hour in 0..23) {
            val time = date.atTime(hour, 0).atZone(zone).toInstant()
            for ((path, track) in listOf(sky.getSunPath(time) to sky.sun, sky.getMoonPath(time) to sky.moon)) {
                assertTrue(getSeparation(path.first(), path.last()) < 0.1f)
                path.zipWithNext { a, b -> assertTrue(getSeparation(a, b) < 6f) }
                assertTrue(path.minOf { getSeparation(it, track.getPosition(time)) } < 6f)
            }
        }
    }

    @Test
    fun hasAnEventOnceOverTheThreeDays() = runBlocking {
        assertEquals(1, calculator.getSky(boston, LocalDate.of(2025, 8, 12)).events.size)
    }

    @ParameterizedTest
    @CsvSource("2025-03-09, 71", "2025-11-02, 73")
    fun coversThreeDaysWhenTheClocksChange(day: String, hours: Long) = runBlocking {
        val sky = calculator.getSky(boston, LocalDate.parse(day))

        assertEquals(Duration.ofHours(hours), Duration.between(sky.start, sky.end))
        assertEquals(6, sky.getSunCrossings(SunTimesMode.Actual).crossings.size)
    }

    private fun assertStage(expected: LightStage, sky: Sky, time: ZonedDateTime) {
        assertEquals(expected, sky.getLightStage(time.toInstant()))
    }

    private fun getSeparation(a: CelestialObservation, b: CelestialObservation): Float {
        return Trigonometry.getAngularDistance(a.azimuth.value, a.altitude, b.azimuth.value, b.altitude)
    }

    companion object {
        private val boston = Coordinate(42.36, -71.06)
        private val svalbard = Coordinate(78.2, 15.6)
        private val date = LocalDate.of(2025, 12, 26)
    }
}

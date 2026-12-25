package com.kylecorry.trail_sense.tools.astronomy.ui

import com.kylecorry.sol.science.astronomy.SunTimesMode
import com.kylecorry.sol.time.Time.rangeAround
import com.kylecorry.sol.time.Time.toInstantRange
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.extensions.SelectedTime
import com.kylecorry.trail_sense.shared.extensions.TimeSelector
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyEvent
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyService
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyTransition
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.LightStage
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.Sky
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.SkyCalculator
import com.kylecorry.trail_sense.tools.astronomy.infrastructure.AstronomyViewMode
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

internal class AstronomyScreenTest {

    @Test
    fun hasNoScreenUntilTheSkyAndLocationLoad() {
        assertNull(getScreen(sky = null))
        assertNull(getScreen(location = null))
    }

    @ParameterizedTest
    @CsvSource("42.40, true", "42.55, false")
    fun hidesTheSkyOfAnotherLocation(latitude: Double, isShown: Boolean) {
        val screen = getScreen(location = Coordinate(latitude, boston.longitude))
        assertEquals(isShown, screen != null)
    }

    @ParameterizedTest
    @CsvSource(
        "2025-12-13T15:30, 2025-12-13T15:30",
        "2025-12-14T11:00, 2025-12-14T11:00",
        "2025-12-14T15:30, 2025-12-13T15:30",
        "2025-12-12T08:00, 2025-12-13T08:00"
    )
    fun usesTheDateOfTheSkyWhileAnotherDateIsLoading(selected: LocalDateTime, expected: LocalDateTime) {
        val screen = requireNotNull(getScreen(time = selected))
        assertEquals(expected.atZone(zone).toInstant(), screen.time)
    }

    @Test
    fun showsTheNextSunEventAndTwilight() {
        val sun = requireNotNull(getScreen(time = noon)).sun
        val sunset = sky.sunDay.times.getValue(SunTimesMode.Actual).set
        val dusk = sky.sunDay.times.getValue(SunTimesMode.Civil).set

        assertEquals(LightStage.Daylight, sun.light)
        assertEquals(true, sun.isUp)
        assertEquals(AstronomyTransition.Set, sun.next?.transition)
        assertEquals(sunset?.toInstant(), sun.next?.time)
        assertEquals(dusk?.toInstant(), sun.nextTwilight?.time)
    }

    @ParameterizedTest
    @EnumSource(SunTimesMode::class, mode = EnumSource.Mode.EXCLUDE, names = ["Actual"])
    fun showsOneTwilightWhenTheSunTimesAreForATwilight(mode: SunTimesMode) {
        val screen = requireNotNull(getScreen(time = noon, settings = settings.copy(sunTimesMode = mode)))
        val times = sky.sunDay.times.getValue(mode)

        assertEquals(times.set?.toInstant(), screen.sun.next?.time)
        assertNull(screen.sun.nextTwilight)
        assertEquals(times, screen.overview.sunTimes)
    }

    @ParameterizedTest
    @CsvSource("Time, true, true", "Time, false, false", "Direction, true, false")
    fun centersOnNowInTheTimeView(viewMode: AstronomyViewMode, isCentered: Boolean, isAroundNow: Boolean) {
        val now = noon.plusHours(3)
        val screen = getScreen(
            time = noon,
            now = now,
            settings = settings.copy(viewMode = viewMode, centerSunAndMoon = isCentered)
        )
        val aroundNow = now.atZone(zone).toInstant().rangeAround(Duration.ofDays(1))
        assertEquals(if (isAroundNow) aroundNow else date.toInstantRange(), screen?.period)
    }

    @Test
    fun changesWhenTheDayChanges() {
        val today = requireNotNull(getScreen(time = noon, now = noon))
        val laterToday = requireNotNull(getScreen(time = noon, now = noon.plusHours(1)))
        val tomorrow = requireNotNull(getScreen(time = noon, now = noon.plusDays(1)))

        assertEquals(today.overview, laterToday.overview)
        assertEquals(date.plusDays(1), tomorrow.overview.today)
    }

    @Test
    fun showsTheDetailsOfTheOpenSheet() {
        val time = noon.atZone(zone)
        val shower = requireNotNull(sky.eventsOnDate.firstOrNull { it.type == AstronomyEvent.MeteorShower })

        assertNull(getScreen(time = noon, sheet = null)?.details)
        assertEquals(
            AstronomyDetails.Sun(sky.sunDay, sky.sun.getPosition(time.toInstant()), SunTimesMode.Actual),
            getScreen(time = noon, sheet = AstronomySheet.Sun)?.details
        )
        assertEquals(
            AstronomyDetails.Moon(
                sky.moonDay,
                sky.moon.getPosition(time.toInstant()),
                AstronomyService().getMoonPhase(time)
            ),
            getScreen(time = noon, sheet = AstronomySheet.Moon)?.details
        )
        assertEquals(
            AstronomyDetails.Event(shower),
            getScreen(time = noon, sheet = AstronomySheet.Event(shower))?.details
        )
    }

    private fun getScreen(
        sky: Sky? = Companion.sky,
        location: Coordinate? = boston,
        time: LocalDateTime = noon,
        now: LocalDateTime = time,
        settings: AstronomySettings = Companion.settings,
        sheet: AstronomySheet? = null
    ): AstronomyScreen? {
        val selected = SelectedTime(
            time.atZone(zone).toInstant(),
            now.atZone(zone).toInstant(),
            isNow = time == now,
            TimeSelector {}
        )
        return AstronomyScreen.from(sky, location, selected, settings, 0f, sheet)
    }

    companion object {
        private val zone = ZoneId.of("America/New_York")
        private val boston = Coordinate(42.36, -71.06)
        private val date = LocalDate.of(2025, 12, 13)
        private val noon = date.atTime(12, 0)
        private val settings = AstronomySettings(
            AstronomyViewMode.Direction,
            SunTimesMode.Actual,
            centerSunAndMoon = false,
            showAtmosphere = true,
            isLowPowerModeOn = false
        )
        private lateinit var originalTimeZone: TimeZone
        private lateinit var sky: Sky

        @JvmStatic
        @BeforeAll
        fun setup() {
            originalTimeZone = TimeZone.getDefault()
            TimeZone.setDefault(TimeZone.getTimeZone(zone))
            sky = runBlocking { SkyCalculator().getSky(boston, date) }
        }

        @JvmStatic
        @AfterAll
        fun tearDown() {
            TimeZone.setDefault(originalTimeZone)
        }
    }
}

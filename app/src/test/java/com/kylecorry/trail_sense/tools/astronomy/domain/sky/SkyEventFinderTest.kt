package com.kylecorry.trail_sense.tools.astronomy.domain.sky

import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyEvent
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyService
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

internal class SkyEventFinderTest {

    private val zone = ZoneId.of("America/New_York")
    private lateinit var originalTimeZone: TimeZone
    private val finder = SkyEventFinder()
    private val boston = Coordinate(42.36, -71.06)

    @BeforeEach
    fun setup() {
        originalTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
    }

    @AfterEach
    fun tearDown() {
        TimeZone.setDefault(originalTimeZone)
    }

    @Test
    fun getsTheEventsTheServiceHasForADate() {
        val shower = finder.getEvents(boston, LocalDate.of(2025, 8, 12))
        val eclipse = finder.getEvents(boston, LocalDate.of(2025, 3, 14))

        assertEquals(AstronomyService().getMeteorShower(boston, LocalDate.of(2025, 8, 12))?.peak, shower.single().peak)
        assertEquals(listOf(AstronomyEvent.LunarEclipse), eclipse.map { it.type })
    }

    @Test
    fun hasNoEventsOnAnOrdinaryDay() {
        assertTrue(finder.getEvents(boston, LocalDate.of(2025, 9, 25)).isEmpty())
    }
}

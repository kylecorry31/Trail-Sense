package com.kylecorry.trail_sense.tools.field_guide.domain

import java.time.Instant
import java.time.Month
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

internal class FieldGuidePageTest {

    @Test
    fun `monthly sighting counts combine different years`() {
        val page = pageWithSightings("2024-05-10T12:00:00Z", "2025-05-20T12:00:00Z", "2025-07-01T12:00:00Z")

        assertEquals(mapOf(Month.MAY to 2, Month.JULY to 1), page.getSightingCountsByMonth(ZoneId.of("UTC")))
    }

    @Test
    fun `monthly sighting counts use local time`() {
        val page = pageWithSightings("2025-06-01T02:00:00Z")

        assertEquals(mapOf(Month.MAY to 1), page.getSightingCountsByMonth(ZoneId.of("America/New_York")))
    }

    @Test
    fun `monthly counts exclude sightings without a time`() {
        val page = pageWithSightings(null)

        assertEquals(emptyMap<Month, Int>(), page.getSightingCountsByMonth(ZoneId.of("UTC")))
    }

    private fun pageWithSightings(vararg times: String?): FieldGuidePage {
        return FieldGuidePage(1, sightings = times.mapIndexed { index, time ->
            Sighting(index.toLong(), 1, time?.let(Instant::parse))
        })
    }
}

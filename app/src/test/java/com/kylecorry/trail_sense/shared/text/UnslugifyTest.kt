package com.kylecorry.trail_sense.shared.text

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class UnslugifyTest {

    @ParameterizedTest
    @CsvSource(
        "weekend-trip, Weekend trip",
        "weekend_trip, Weekend trip",
        "weekend--trip, Weekend trip",
        "-weekend-trip-, Weekend trip",
        "Weekend Trip, Weekend Trip",
        "3-day-hike, 3 day hike",
        "weekend, Weekend",
        "'', ''",
        "-, ''"
    )
    fun `turns a slug into readable words`(slug: String, expected: String) {
        assertEquals(expected, slug.unslugify())
    }
}

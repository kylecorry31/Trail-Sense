package com.kylecorry.trail_sense.shared.dem

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class SlopeGridTest {

    @ParameterizedTest
    @CsvSource(
        "9, false, 60",
        "9, true, 30",
        "10, false, 30",
        "10, true, 15",
        "11, false, 15",
        "11, true, 15",
        "12, false, 7.5",
        "13, false, 7.5",
        "14, true, 7.5",
        "15, false, 7.5",
        "18, true, 7.5",
        "21, false, 7.5"
    )
    fun `measures slope over the expected distance`(zoomLevel: Int, highResolution: Boolean, expectedArcSeconds: Double) {
        val grid = SlopeGrid.fromZoomLevel(zoomLevel, highResolution)!!
        assertEquals(expectedArcSeconds, grid.resolution * grid.neighborDistance * 3600, 0.0001)
    }
}

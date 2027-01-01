package com.kylecorry.trail_sense.tools.astronomy.map_layers

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class SolarEclipseShadingTest {
    @ParameterizedTest
    @CsvSource("0, 0", "0.04, 0", "0.06, 20", "0.15, 40", "0.55, 120", "0.85, 180", "0.95, 190", "0.99, 200", "1, 200")
    fun `banded alpha matches obscuration`(obscuration: Double, expected: Int) {
        assertEquals(expected, SolarEclipseShading.getBandedAlpha(obscuration, 0.001))
        assertEquals(expected, SolarEclipseShading.getBandedAlpha(obscuration, 0.0))
    }

    @ParameterizedTest
    @CsvSource("0.4994, 100", "0.5, 110", "0.5006, 120")
    fun `banded alpha blends across one pixel`(obscuration: Double, expected: Int) {
        assertEquals(expected, SolarEclipseShading.getBandedAlpha(obscuration, 0.001))
    }
}

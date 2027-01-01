package com.kylecorry.trail_sense.tools.astronomy.map_layers

import com.kylecorry.sol.math.trigonometry.Trigonometry.sinDegrees
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class NightShadingTest {

    @ParameterizedTest
    @CsvSource(
        "90, 0", "-0.8, 0", "-0.9, 50", "-5.9, 50", "-6.1, 100", "-11.9, 100",
        "-12.1, 150", "-17.9, 150", "-18.1, 200", "-90, 200"
    )
    fun `banded alpha matches twilight`(altitude: Double, expected: Int) {
        assertEquals(expected, NightShading.getBandedAlpha(sinDegrees(altitude), Math.toRadians(0.01)))
    }

    @ParameterizedTest
    @CsvSource("0.6, 50", "0.25, 63", "0, 75", "-0.25, 88", "-0.6, 100")
    fun `banded alpha blends across one pixel`(pixelsFromEdge: Double, expected: Int) {
        val pixelDegrees = 0.01
        val altitude = -6 + pixelsFromEdge * pixelDegrees
        assertEquals(
            expected.toDouble(),
            NightShading.getBandedAlpha(sinDegrees(altitude), Math.toRadians(pixelDegrees)).toDouble(),
            1.0
        )
    }

    @ParameterizedTest
    @CsvSource("90, 0", "0, 0", "-4.5, 50", "-9, 100", "-13.5, 150", "-18, 200", "-90, 200")
    fun `smooth alpha is linear with altitude`(altitude: Double, expected: Int) {
        assertEquals(expected, NightShading.getSmoothAlpha(sinDegrees(altitude)))
    }
}

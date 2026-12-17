package com.kylecorry.trail_sense.shared.dem

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class DEMExtensionsTest {

    @ParameterizedTest
    @ValueSource(ints = [2, 4, 32])
    fun slopeIsTheSameOnAFinerGrid(scale: Int) {
        val expected = getSlopeVector(30.0, 40.0, 5, 7, { x, y -> getElevation(x * 30f, y * 40f) })

        val actual = getSlopeVector(
            30.0 / scale,
            40.0 / scale,
            5 * scale,
            7 * scale,
            { x, y -> getElevation(x * 30f / scale, y * 40f / scale) },
            scale
        )

        assertEquals(expected.x, actual.x, 0.0001f)
        assertEquals(expected.y, actual.y, 0.0001f)
    }

    private fun getElevation(x: Float, y: Float): Float {
        return x * x / 500f + y * y * y / 100000f
    }
}

package com.kylecorry.trail_sense.shared.dem.map_layers

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

internal class HillshadeMapTileSourceTest {

    @Test
    fun singleLightComesFromTheAzimuth() {
        assertEquals(listOf(315f), getLightAzimuths(315f, 1, 45f))
    }

    @Test
    fun multipleLightsAreCenteredOnTheAzimuth() {
        assertEquals(listOf(225f, 270f, 315f, 360f, 405f), getLightAzimuths(315f, 5, 45f))
    }
}

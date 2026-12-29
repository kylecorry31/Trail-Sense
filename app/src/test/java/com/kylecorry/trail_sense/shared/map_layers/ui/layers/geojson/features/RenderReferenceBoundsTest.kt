package com.kylecorry.trail_sense.shared.map_layers.ui.layers.geojson.features

import com.kylecorry.sol.science.geology.CoordinateBounds
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class RenderReferenceBoundsTest {
    @Test
    fun narrowViewsKeepTheirCorners() {
        val bounds = CoordinateBounds(40.0, -135.0, 10.0, 135.0)
        assertSame(bounds, bounds.renderReferenceBounds(180.0))
    }

    @Test
    fun wideViewsKeepLatitudeAndWrapAroundTheCamera() {
        val bounds = CoordinateBounds(75.0, -90.0, -10.0, 80.0)
        assertEquals(CoordinateBounds(75.0, -136.0, -10.0, 134.0), bounds.renderReferenceBounds(179.0))
    }

    @Test
    fun worldViewUsesTheCameraLongitude() {
        val reference = CoordinateBounds.world.renderReferenceBounds(-179.0)
        assertEquals(136.0, reference.west)
        assertEquals(-134.0, reference.east)
    }
}

package com.kylecorry.trail_sense.shared.map_layers.ui.layers

import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.units.Coordinate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class IMapViewProjectionTest {

    @ParameterizedTest
    @CsvSource(
        "-71, 90, -116, -26",
        "0, 208, -104, 104",
        "-71, 208, -175, 33",
        "-100, 208, 156, 4",
        "100, 208, -4, -156",
        "-71, 350, 114, 104",
        "-71, 378, -180, 180",
        "0, 790, -180, 180",
    )
    fun `finds the geographic bounds of the visible map`(centerLongitude: Double, widthDegrees: Float, west: Double, east: Double) {
        val halfWidth = widthDegrees / 2
        val corners = listOf(
            PixelCoordinate(-halfWidth, 40f),
            PixelCoordinate(halfWidth, 40f),
            PixelCoordinate(-halfWidth, -40f),
            PixelCoordinate(halfWidth, -40f)
        )

        val bounds = OnePixelPerDegreeProjection(Coordinate(10.0, centerLongitude))
            .getBounds(PixelCoordinate(0f, 0f), corners)

        assertEquals(west, bounds.west, 0.001)
        assertEquals(east, bounds.east, 0.001)
        assertEquals(50.0, bounds.north, 0.001)
        assertEquals(-30.0, bounds.south, 0.001)
    }

    private class OnePixelPerDegreeProjection(override val center: Coordinate) : IMapViewProjection {
        override val resolutionPixels = 1f
        override val zoom = 1f
        override val resolution = 1f

        override fun toPixels(latitude: Double, longitude: Double): Vector2 {
            return Vector2((longitude - center.longitude).toFloat(), (center.latitude - latitude).toFloat())
        }

        override fun toPixels(location: Coordinate): Vector2 {
            return toPixels(location.latitude, location.longitude)
        }

        override fun toCoordinate(pixel: Vector2): Coordinate {
            return Coordinate(center.latitude - pixel.y, Coordinate.toLongitude(center.longitude + pixel.x))
        }
    }
}

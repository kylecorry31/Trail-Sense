package com.kylecorry.trail_sense.shared.andromeda_temp

import com.kylecorry.sol.units.Coordinate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class LocalPlaneTest {

    @ParameterizedTest
    @CsvSource(
        "42.0, -71.0, 42.01, -71.0, 0, 1112",
        "42.0, -71.0, 42.0, -71.01, -826.4, 0",
        "0.0, 0.0, -0.01, 0.01, 1112, -1112",
        "0.0, 179.995, 0.0, -179.995, 1112, 0",
        "0.0, -179.995, 0.0, 179.995, -1112, 0"
    )
    fun convertsBetweenCoordinatesAndMeters(
        originLatitude: Double,
        originLongitude: Double,
        latitude: Double,
        longitude: Double,
        east: Float,
        north: Float
    ) {
        val plane = LocalPlane(Coordinate(originLatitude, originLongitude))
        val location = Coordinate(latitude, longitude)

        val meters = plane.toMeters(location)

        assertEquals(east, meters.x, 0.5f)
        assertEquals(north, meters.y, 0.5f)
        assertEquals(location, plane.toCoordinate(meters))
    }
}

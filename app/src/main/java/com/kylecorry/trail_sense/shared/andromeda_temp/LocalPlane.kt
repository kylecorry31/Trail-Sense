package com.kylecorry.trail_sense.shared.andromeda_temp

import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.math.trigonometry.Trigonometry
import com.kylecorry.sol.science.geology.Geology
import com.kylecorry.sol.units.Coordinate
import kotlin.math.PI

// WHY: A flat approximation is accurate over short distances and much cheaper than geodesic math
class LocalPlane(origin: Coordinate) {
    private val originLatitude = origin.latitude
    private val originLongitude = origin.longitude
    private val metersPerDegreeLongitude = METERS_PER_DEGREE * Trigonometry.cosDegrees(originLatitude)

    fun toMeters(location: Coordinate): Vector2 {
        return toMeters(location.latitude, location.longitude)
    }

    /**
     * @return the meters east (x) and north (y) of the origin
     */
    fun toMeters(latitude: Double, longitude: Double): Vector2 {
        return Vector2(
            (Coordinate.toLongitude(longitude - originLongitude) * metersPerDegreeLongitude).toFloat(),
            ((latitude - originLatitude) * METERS_PER_DEGREE).toFloat()
        )
    }

    /**
     * @param meters the meters east (x) and north (y) of the origin
     */
    fun toCoordinate(meters: Vector2): Coordinate {
        return Coordinate(
            originLatitude + meters.y / METERS_PER_DEGREE,
            originLongitude + meters.x / metersPerDegreeLongitude
        )
    }

    private companion object {
        const val METERS_PER_DEGREE: Double = Geology.EARTH_AVERAGE_RADIUS * PI / 180.0
    }
}

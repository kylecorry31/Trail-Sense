package com.kylecorry.trail_sense.test_utils

import com.kylecorry.lynx.edgeDouble
import com.kylecorry.sol.units.Coordinate
import kotlin.random.Random

/** Anywhere on Earth, favoring the poles, the antimeridian and zero */
fun Random.coordinate(maxLatitude: Double = 90.0): Coordinate {
    return Coordinate(edgeDouble(-maxLatitude, maxLatitude), edgeDouble(-180.0, 180.0))
}

// A location within maxDegrees of latitude and longitude of the center
fun Random.coordinateNear(center: Coordinate, maxDegrees: Double): Coordinate {
    return Coordinate(
        center.latitude + edgeDouble(-maxDegrees, maxDegrees),
        Coordinate.toLongitude(center.longitude + edgeDouble(-maxDegrees, maxDegrees))
    )
}

package com.kylecorry.trail_sense.test_utils

import com.kylecorry.lynx.edgeCaseDouble
import com.kylecorry.sol.units.Coordinate
import kotlin.random.Random

/** Anywhere on Earth, favoring the poles, the antimeridian and zero */
fun Random.coordinate(maxLatitude: Double = 90.0): Coordinate {
    return Coordinate(edgeCaseDouble(-maxLatitude, maxLatitude), edgeCaseDouble(-180.0, 180.0))
}

// A location within maxDegrees of latitude and longitude of the center
fun Random.coordinateNear(center: Coordinate, maxDegrees: Double): Coordinate {
    return Coordinate(
        center.latitude + edgeCaseDouble(-maxDegrees, maxDegrees),
        Coordinate.toLongitude(center.longitude + edgeCaseDouble(-maxDegrees, maxDegrees))
    )
}

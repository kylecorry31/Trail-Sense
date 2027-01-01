package com.kylecorry.trail_sense.test_utils

import com.kylecorry.lynx.anyDouble
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyOf
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.anyWeighted
import com.kylecorry.lynx.value
import com.kylecorry.sol.units.Coordinate

/** Anywhere on Earth, favoring the poles, the antimeridian and zero */
fun anyCoordinate(maxLatitude: Double = 90.0) = anyValue {
    Coordinate(anyDouble(-maxLatitude, maxLatitude).value, anyDouble(-180.0, 180.0).value)
}

// A location within maxDegrees of latitude and longitude of the center
fun anyCoordinateNear(center: Coordinate, maxDegrees: Double) = anyValue {
    Coordinate(
        center.latitude + anyDouble(-maxDegrees, maxDegrees).value,
        Coordinate.toLongitude(center.longitude + anyDouble(-maxDegrees, maxDegrees).value)
    )
}

// A GPS track pauses one step in five, so consecutive points can have the same location.
fun anyTrackStep(previous: Coordinate, maxDegrees: Double) = anyWeighted(
    1 to anyOf(previous),
    4 to anyCoordinateNear(previous, maxDegrees)
)

// Draw without replacement so a failure can replay the same ordering.
fun <T> anyPermutation(items: List<T>) = anyValue {
    val remaining = items.toMutableList()
    List(items.size) {
        val index = anyInt(0, remaining.lastIndex, favorEdgeCases = false).value
        remaining.removeAt(index)
    }
}

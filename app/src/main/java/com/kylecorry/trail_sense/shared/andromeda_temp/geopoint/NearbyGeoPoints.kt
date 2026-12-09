package com.kylecorry.trail_sense.shared.andromeda_temp.geopoint

import com.kylecorry.sol.math.trigonometry.Trigonometry.cosDegrees
import com.kylecorry.sol.units.Coordinate
import kotlin.math.max

private const val METERS_PER_DEGREE = 111_000.0
private const val MIN_COS_LATITUDE = 0.01

class NearbyGeoPoint(
    val location: Coordinate,
    val distanceMeters: Float,
    private val cell: GeoPointCell,
    private val index: Int
) {
    /**
     * @return null if the file has no such field
     */
    fun getValue(field: String): Float? {
        return cell.getValues(field)?.get(index)
    }
}

/**
 * @return the points within the radius of the location, closest first
 */
suspend fun GeoPointFile.getNearbyPoints(location: Coordinate, radiusMeters: Double): List<NearbyGeoPoint> {
    val latitudeRadius = radiusMeters / METERS_PER_DEGREE
    val longitudeRadius = latitudeRadius / max(cosDegrees(location.latitude), MIN_COS_LATITUDE)
    val cells = getCells(
        location.latitude - latitudeRadius,
        location.latitude + latitudeRadius,
        location.longitude - longitudeRadius,
        location.longitude + longitudeRadius
    )
    return cells
        .flatMap { cell ->
            (0 until cell.size).map { i ->
                val point = Coordinate(cell.latitudes[i], cell.longitudes[i])
                NearbyGeoPoint(point, location.distanceTo(point), cell, i)
            }
        }
        .filter { it.distanceMeters <= radiusMeters }
        .sortedBy { it.distanceMeters }
}

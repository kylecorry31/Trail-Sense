package com.kylecorry.trail_sense.shared.map_layers.ui.layers

import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.sol.math.trigonometry.Trigonometry.deltaAngle
import com.kylecorry.sol.science.geography.projections.IMapProjection
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate

interface IMapViewProjection : IMapProjection {
    val resolutionPixels: Float
    val zoom: Float
    val resolution: Float
    val center: Coordinate
}

private const val LONGITUDE_STEPS = 4

/**
 * @param centerPixel the pixel in the middle of the corners
 */
fun IMapViewProjection.getBounds(centerPixel: PixelCoordinate, corners: List<PixelCoordinate>): CoordinateBounds {
    val coordinates = corners.map { toCoordinate(it) }
    val offsets = corners.map { getLongitudeOffset(centerPixel, it) }
    val isFullWorld = offsets.max() - offsets.min() >= 360f

    return CoordinateBounds(
        coordinates.maxOf { it.latitude },
        if (isFullWorld) 180.0 else coordinates[offsets.indexOf(offsets.max())].longitude,
        coordinates.minOf { it.latitude },
        if (isFullWorld) -180.0 else coordinates[offsets.indexOf(offsets.min())].longitude
    )
}

private fun IMapViewProjection.getLongitudeOffset(from: PixelCoordinate, to: PixelCoordinate): Float {
    // WHY: Longitudes wrap at 180 degrees, so the direction is only known between points less than 180 degrees apart
    val longitudes = (0..LONGITUDE_STEPS).map {
        val percent = it / LONGITUDE_STEPS.toFloat()
        val pixel = PixelCoordinate(from.x + (to.x - from.x) * percent, from.y + (to.y - from.y) * percent)
        toCoordinate(pixel).longitude.toFloat()
    }
    return longitudes.zipWithNext { a, b -> deltaAngle(a, b) }.sum()
}

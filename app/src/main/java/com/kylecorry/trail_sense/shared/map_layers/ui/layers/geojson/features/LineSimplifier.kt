package com.kylecorry.trail_sense.shared.map_layers.ui.layers.geojson.features

import com.kylecorry.andromeda.geojson.GeoJsonPosition
import com.kylecorry.sol.math.filters.RDPFilter
import com.kylecorry.sol.math.geometry.Geometry
import com.kylecorry.sol.math.geometry.Line
import com.kylecorry.sol.science.geography.projections.IMapProjection
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import kotlin.math.absoluteValue
import kotlin.math.min

internal object LineSimplifier {
    private const val MAX_FLAT_SEGMENT_DEGREES = 90.0

    fun simplify(
        line: List<GeoJsonPosition>,
        projection: IMapProjection,
        tolerance: Float,
        bounds: CoordinateBounds
    ): List<Coordinate> {
        val pixels = line.map { projection.toPixels(it.coordinate) }
        val filter = if (bounds.widthDegrees() <= MAX_FLAT_SEGMENT_DEGREES) {
            RDPFilter<Int>(tolerance) { index, start, end ->
                Geometry.pointLineDistance(pixels[index], Line(pixels[start], pixels[end]))
            }
        } else {
            val longitudes = getContinuousLongitudes(line)
            RDPFilter<Int>(tolerance) { index, startIndex, endIndex ->
                // WHY: A long segment goes the wrong way around the world once the map is panned
                if ((longitudes[startIndex] - longitudes[endIndex]).absoluteValue > MAX_FLAT_SEGMENT_DEGREES) {
                    val distanceToStart = (longitudes[index] - longitudes[startIndex]).absoluteValue
                    val distanceToEnd = (longitudes[index] - longitudes[endIndex]).absoluteValue
                    tolerance + min(distanceToStart, distanceToEnd).toFloat()
                } else {
                    Geometry.pointLineDistance(pixels[index], Line(pixels[startIndex], pixels[endIndex]))
                }
            }
        }
        return filter.filter(line.indices.toList()).map { line[it].coordinate }
    }

    /**
     * @return the longitudes without a jump where the line crosses 180 degrees, so they may be out of the normal range
     */
    private fun getContinuousLongitudes(line: List<GeoJsonPosition>): DoubleArray {
        val longitudes = DoubleArray(line.size) { line[it].coordinate.longitude }
        for (i in 1 until longitudes.size) {
            val delta = line[i].coordinate.longitude - line[i - 1].coordinate.longitude
            longitudes[i] = longitudes[i - 1] + Coordinate.toLongitude(delta)
        }
        return longitudes
    }
}

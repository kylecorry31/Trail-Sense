package com.kylecorry.trail_sense.tools.map.infrastructure

import android.graphics.RectF

/**
 * @param rings the exterior followed by the holes, each as interleaved longitude and latitude pairs (degrees)
 * @param bounds the longitude (left, right) and latitude (top is the south, bottom is the north) bounds
 */
class LandPolygon(val rings: List<FloatArray>, val bounds: RectF)

/**
 * @param coloredAreas polygons by color, which extend past the coast, so they only apply over land
 */
class LandShapes(
    val land: List<LandPolygon>,
    val lakes: List<LandPolygon>,
    val landColor: Int,
    val coloredAreas: List<Pair<Int, List<LandPolygon>>>
)

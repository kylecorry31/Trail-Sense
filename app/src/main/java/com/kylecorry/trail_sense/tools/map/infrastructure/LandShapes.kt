package com.kylecorry.trail_sense.tools.map.infrastructure

import android.graphics.RectF

/**
 * @param rings the exterior followed by the holes, each as interleaved longitude and latitude pairs (degrees)
 * @param bounds the longitude (left, right) and latitude (top is the south, bottom is the north) bounds
 */
class LandPolygon(val rings: List<FloatArray>, val bounds: RectF) {
    internal val sections = if (rings.any { it.size > SECTION_SIZE }) {
        rings.map { ring ->
            Array((ring.size + SECTION_SIZE - 1) / SECTION_SIZE) { section ->
                val start = section * SECTION_SIZE
                val end = minOf(start + SECTION_SIZE, ring.size)
                val area = RectF(ring[start], ring[start + 1], ring[start], ring[start + 1])
                for (i in start + 2 until end step 2) {
                    area.union(ring[i], ring[i + 1])
                }
                area
            }
        }
    } else null

    companion object {
        internal const val SECTION_SIZE = 128
    }
}

/**
 * @param coloredAreas polygons by color, which extend past the coast, so they only apply over land
 */
class LandShapes(
    val land: List<LandPolygon>,
    val lakes: List<LandPolygon>,
    val landColor: Int,
    val coloredAreas: List<Pair<Int, List<LandPolygon>>>
)

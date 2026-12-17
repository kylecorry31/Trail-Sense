package com.kylecorry.trail_sense.shared.dem

import kotlin.math.min
import kotlin.math.roundToInt

class SlopeGrid private constructor(val resolution: Double, val neighborDistance: Int) {

    companion object {
        private const val FULL_DETAIL_ZOOM_LEVEL = 12

        fun fromZoomLevel(zoomLevel: Int, highResolution: Boolean): SlopeGrid? {
            val zoomToResolutionMap = if (highResolution) {
                DEM.HIGH_RESOLUTION_ZOOM_TO_RESOLUTION
            } else {
                DEM.LOW_RESOLUTION_ZOOM_TO_RESOLUTION
            }
            val tileResolution = zoomToResolutionMap[zoomLevel] ?: return null
            val resolution = if (zoomLevel >= FULL_DETAIL_ZOOM_LEVEL) {
                min(tileResolution, DEM.SLOPE_RESOLUTION)
            } else {
                tileResolution
            }
            val neighborDistance = (DEM.SLOPE_RESOLUTION / resolution).roundToInt().coerceAtLeast(1)
            return SlopeGrid(resolution, neighborDistance)
        }
    }
}

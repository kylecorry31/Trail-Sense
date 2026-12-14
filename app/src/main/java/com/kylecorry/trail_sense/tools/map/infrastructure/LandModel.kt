package com.kylecorry.trail_sense.tools.map.infrastructure

import android.graphics.RectF
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.data.AssetInputStreamable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

object LandModel {

    private const val SHAPES_ASSET = "land/land.bin"
    private const val COASTAL_LOCATION_SPACING_KM = 10f
    private const val KM_PER_DEGREE = 111.32f

    private val lock = Mutex()
    private var shapes: LandShapes? = null

    suspend fun getShapes(): LandShapes = onIO {
        lock.withLock {
            shapes ?: load().also { shapes = it }
        }
    }

    suspend fun clearCache() {
        lock.withLock {
            shapes = null
        }
    }

    suspend fun getCoastalLocations(bounds: CoordinateBounds): List<Coordinate> = onIO {
        val land = getShapes().land
        val east = if (bounds.east < bounds.west) bounds.east + 360 else bounds.east
        val area = RectF(bounds.west.toFloat(), bounds.south.toFloat(), east.toFloat(), bounds.north.toFloat())
        val coastalLocations = mutableListOf<Coordinate>()

        // WHY: An area past the antimeridian sees the polygons on the other side of it
        for (shift in listOf(-360f, 0f, 360f)) {
            val shiftedArea = RectF(area).apply { offset(-shift, 0f) }
            for (polygon in land) {
                if (!RectF.intersects(polygon.bounds, shiftedArea)) {
                    continue
                }
                for (ring in polygon.rings) {
                    forEachCoastPoint(ring) { longitude, latitude ->
                        if (shiftedArea.contains(longitude, latitude)) {
                            coastalLocations.add(
                                Coordinate(latitude.toDouble(), Coordinate.toLongitude(longitude.toDouble()))
                            )
                        }
                    }
                }
            }
        }

        coastalLocations
    }

    private suspend fun load(): LandShapes {
        val stream = checkNotNull(AssetInputStreamable(SHAPES_ASSET).getInputStream())
        return LandShapesReader.read(stream)
    }

    private inline fun forEachCoastPoint(ring: FloatArray, action: (longitude: Float, latitude: Float) -> Unit) {
        var distanceToNext = 0f
        for (i in ring.indices step 2) {
            val next = (i + 2) % ring.size
            // WHY: Polygons are split at the antimeridian, so the edges along it are not coast
            if (abs(ring[i]) == 180f && ring[next] == ring[i]) {
                continue
            }
            val deltaLongitude = ring[next] - ring[i]
            val deltaLatitude = ring[next + 1] - ring[i + 1]
            val longitudeScale = cos(Math.toRadians(ring[i + 1].toDouble())).toFloat()
            val length = hypot(deltaLongitude * longitudeScale, deltaLatitude) * KM_PER_DEGREE
            var distance = distanceToNext
            while (distance < length) {
                val fraction = distance / length
                action(ring[i] + deltaLongitude * fraction, ring[i + 1] + deltaLatitude * fraction)
                distance += COASTAL_LOCATION_SPACING_KM
            }
            distanceToNext = distance - length
        }
    }
}

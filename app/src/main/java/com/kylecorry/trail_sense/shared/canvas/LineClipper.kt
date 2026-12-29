package com.kylecorry.trail_sense.shared.canvas

import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.math.filters.RDPFilter
import com.kylecorry.sol.math.geometry.Geometry
import com.kylecorry.sol.math.geometry.Line
import com.kylecorry.sol.math.geometry.Rectangle
import com.kylecorry.trail_sense.shared.extensions.isSamePixel
import com.kylecorry.trail_sense.shared.toVector2
import kotlin.math.absoluteValue
import kotlin.math.max
import kotlin.math.min

class LineClipper {

    fun clipPaths(
        paths: List<List<PixelCoordinate>>,
        bounds: Rectangle,
        reuse: FloatArray? = null
    ): FloatArray {
        var size = 0
        for (path in paths) {
            if (path.size < 2) continue
            if (path.any { it.x !in bounds.left..bounds.right || it.y !in 0f..bounds.height() }) {
                val output = mutableListOf<Float>()
                paths.forEach { clip(it, bounds, output) }
                return output.toFloatArray()
            }
            size += (path.size - 1) * 4
        }

        val segments = reuse?.takeIf { it.size == size } ?: FloatArray(size)
        var index = 0
        for (path in paths) {
            var previous = path.firstOrNull() ?: continue
            for (i in 1 until path.size) {
                val point = path[i]
                if (previous.isSamePixel(point)) continue
                segments[index++] = previous.x
                segments[index++] = previous.y
                segments[index++] = point.x
                segments[index++] = point.y
                previous = point
            }
        }
        return if (index == size) segments else segments.copyOf(index)
    }

    fun clip(
        pixels: List<PixelCoordinate>,
        bounds: Rectangle,
        output: MutableList<Float>,
        origin: PixelCoordinate = PixelCoordinate(0f, 0f),
        preventLineWrapping: Boolean = false,
        rdpFilterEpsilon: Float? = null,
        zValues: List<Float>? = null,
        zOutput: MutableList<Float>? = null
    ) {
        val vectors = pixels.map { it.toVector2(bounds.top) }

        if (isOutOfBounds(vectors, bounds)) {
            return
        }

        val filter =
            if (rdpFilterEpsilon != null) RDPFilter<Int>(rdpFilterEpsilon) { pointIdx, startIdx, endIdx ->
                Geometry.pointLineDistance(
                    vectors[pointIdx],
                    Line(vectors[startIdx], vectors[endIdx])
                ).absoluteValue
            } else null

        val filteredIndices = filter?.filter(pixels.indices.toList()) ?: pixels.indices

        val multiplier = 1.5f

        val minX = bounds.width() * -multiplier
        val maxX = bounds.width() * (1 + multiplier)
        val minY = bounds.height() * -multiplier
        val maxY = bounds.height() * (1 + multiplier)

        var previous: PixelCoordinate? = null
        var previousVector: Vector2? = null
        var previousZ: Float? = null

        for (idx in filteredIndices) {
            val pixel = pixels[idx]
            val z = zValues?.getOrNull(idx)
            val vector = vectors[idx]
            if (pixel.x.isNaN() || pixel.y.isNaN()) continue
            // WHY: Lines that cross the entire screen are behind the camera
            val isLineInvalid = preventLineWrapping && previous != null &&
                    (pixel.x < minX && previous.x > maxX ||
                            pixel.x > maxX && previous.x < minX ||
                            pixel.y < minY && previous.y > maxY ||
                            pixel.y > maxY && previous.y < minY)

            if (previous != null && previousVector != null && !isLineInvalid) {
                if (previous.isSamePixel(pixel)) {
                    continue
                }
                addLine(
                    bounds,
                    previous,
                    previousVector,
                    pixel,
                    vector,
                    origin,
                    output,
                    previousZ,
                    z,
                    zOutput
                )
            }
            previous = pixel
            previousVector = vector
            previousZ = z
        }
    }

    private fun isOutOfBounds(pixels: List<Vector2>, bounds: Rectangle): Boolean {
        for (i in 1 until pixels.size) {
            val start = pixels[i - 1]
            val end = pixels[i]
            if (!(start.x < bounds.left && end.x < bounds.left ||
                        start.x > bounds.right && end.x > bounds.right ||
                        start.y < bounds.bottom && end.y < bounds.bottom ||
                        start.y > bounds.top && end.y > bounds.top)
            ) {
                return false
            }
        }

        return true
    }

    private fun addLine(
        bounds: Rectangle,
        start: PixelCoordinate,
        startVector: Vector2,
        end: PixelCoordinate,
        endVector: Vector2,
        origin: PixelCoordinate,
        lines: MutableList<Float>,
        startZ: Float?,
        endZ: Float?,
        zOutput: MutableList<Float>?
    ) {
        val visible = getVisiblePart(startVector, endVector, bounds) ?: return
        addPoint(start, end, visible.start, origin, lines)
        addPoint(start, end, visible.end, origin, lines)
        zOutput?.add(interpolateZ(startZ, endZ, visible.start))
        zOutput?.add(interpolateZ(startZ, endZ, visible.end))
    }

    private fun addPoint(
        start: PixelCoordinate,
        end: PixelCoordinate,
        amount: Float,
        origin: PixelCoordinate,
        lines: MutableList<Float>
    ) {
        val isEnd = amount == 1f
        lines.add((if (isEnd) end.x else start.x + (end.x - start.x) * amount) - origin.x)
        lines.add((if (isEnd) end.y else start.y + (end.y - start.y) * amount) - origin.y)
    }

    /**
     * Uses the Liang-Barsky algorithm
     * @return the fractions of the way from start to end that are inside the bounds, or null if none of it is
     */
    private fun getVisiblePart(start: Vector2, end: Vector2, bounds: Rectangle): Range<Float>? {
        val x = getVisiblePart(start.x, end.x, bounds.left, bounds.right) ?: return null
        val y = getVisiblePart(start.y, end.y, bounds.bottom, bounds.top) ?: return null
        val from = max(x.start, y.start)
        val to = min(x.end, y.end)
        return if (from < to) Range(from, to) else null
    }

    private fun getVisiblePart(start: Float, end: Float, min: Float, max: Float): Range<Float>? {
        val delta = end - start
        if (delta == 0f) {
            return if (start in min..max) Range(0f, 1f) else null
        }
        val first = (min - start) / delta
        val second = (max - start) / delta
        return Range(min(first, second).coerceAtLeast(0f), max(first, second).coerceAtMost(1f))
    }

    private fun interpolateZ(start: Float?, end: Float?, t: Float): Float {
        if (start == null || end == null) {
            return start ?: end ?: 0f
        }
        return start + (end - start) * t
    }

}

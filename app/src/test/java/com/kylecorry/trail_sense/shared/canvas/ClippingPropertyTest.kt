package com.kylecorry.trail_sense.shared.canvas

import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.lynx.Sample
import com.kylecorry.lynx.anyBoolean
import com.kylecorry.lynx.anyFloat
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyPair
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.sol.math.geometry.Rectangle
import com.kylecorry.trail_sense.test_utils.Approximately
import org.junit.jupiter.api.Test

/**
 * Cutting lines and polygons to the screen before drawing them.
 * Generated: points on, near and far off a 100 x 80 screen, including points exactly on its edges.
 */
class ClippingPropertyTest {

    private val width = 100f
    private val height = 80f
    // Allowed rounding error in pixels
    private val slack = 0.01f

    // Lines are clipped with y pointing up, and polygons with y pointing down
    private val lineBounds = Rectangle(0f, height, width, 0f)
    private val polygonBounds = Rectangle(0f, 0f, width, height)

    private fun anyPixel() = anyValue {
        // WHY: Multiples of the screen size put points on the edges and lines along them
        if (anyBoolean().value) {
            PixelCoordinate(anyInt(-4, 8).value * width / 4, anyInt(-4, 8).value * height / 4)
        } else {
            PixelCoordinate(anyFloat(-500f, 600f).value, anyFloat(-500f, 600f).value)
        }
    }

    // Up to 4 lines of up to 8 points, including empty and single point lines
    private fun anyPaths() = anyList(anyList(anyPixel(), 0..8), 0..4)

    private fun anyPolygon() = anyList(anyPixel(), 3..8)

    // Sample points on the screen, used to compare which areas are filled
    private fun anyScreenPoints() = anyValue {
        List(20) {
            PixelCoordinate(anyFloat(1f, width - 1).value, anyFloat(1f, height - 1).value)
        }
    }

    private fun PixelCoordinate.isOnScreen(): Boolean {
        return x in -slack..width + slack && y in -slack..height + slack
    }

    /**
     * The expected result for many paths: each path clipped on its own, then appended.
     * The output is a flat list of x, y values.
     */
    private fun clipOneAtATime(paths: List<List<PixelCoordinate>>): List<Float> {
        val output = mutableListOf<Float>()
        paths.forEach { LineClipper().clip(it, lineBounds, output) }
        return output
    }

    @Test
    fun `clipped lines stay on screen`() {
        checkThat(anyPaths()).satisfies { paths ->
            val points = LineClipper().clipPaths(paths, lineBounds).toList().chunked(2)
            points.all { (x, y) -> PixelCoordinate(x, y).isOnScreen() }
        }
    }

    @Test
    fun `clipping paths together matches clipping them one at a time`() {
        checkThat(anyPaths()).satisfies { paths ->
            val together = LineClipper().clipPaths(paths, lineBounds).toList()
            val separate = clipOneAtATime(paths)
            Approximately.equal(together, separate, tolerance = slack)
        }
    }

    @Test
    fun `clipped polygons stay on screen`() {
        checkThat(anyPolygon()).satisfies { polygon ->
            PolygonClipper().clip(polygon, polygonBounds).all { it.isOnScreen() }
        }
    }

    @Test
    fun `clipping a polygon keeps the same area of the screen filled`() {
        checkThat(anyPair(anyPolygon(), anyScreenPoints())).satisfies { polygon, points ->
            val clipped = PolygonClipper().clip(polygon, polygonBounds)
            points
                // Points on an edge can go either way
                .filter { distanceToEdges(it, polygon) > 0.1f }
                .all { isInside(it, polygon) == isInside(it, clipped) }
        }
    }

    // The sides of a polygon, including the one closing it
    private fun edges(polygon: List<PixelCoordinate>): List<Pair<PixelCoordinate, PixelCoordinate>> {
        return polygon.indices.map { polygon[it] to polygon[(it + 1) % polygon.size] }
    }

    // Ray casting: a point is inside if a ray to the right crosses an odd number of edges
    private fun isInside(point: PixelCoordinate, polygon: List<PixelCoordinate>): Boolean {
        val crossings = edges(polygon).count { (a, b) ->
            (a.y > point.y) != (b.y > point.y) && point.x < a.x + (b.x - a.x) * (point.y - a.y) / (b.y - a.y)
        }
        return crossings % 2 == 1
    }

    // How far a point is from the outline: the closest point on each side, then the smallest distance
    private fun distanceToEdges(point: PixelCoordinate, polygon: List<PixelCoordinate>): Float {
        return edges(polygon).minOf { (a, b) ->
            val dx = b.x - a.x
            val dy = b.y - a.y
            val lengthSquared = dx * dx + dy * dy
            val t = if (lengthSquared == 0f) 0f else ((point.x - a.x) * dx + (point.y - a.y) * dy) / lengthSquared
            val closest = t.coerceIn(0f, 1f)
            point.distanceTo(PixelCoordinate(a.x + dx * closest, a.y + dy * closest))
        }
    }
}

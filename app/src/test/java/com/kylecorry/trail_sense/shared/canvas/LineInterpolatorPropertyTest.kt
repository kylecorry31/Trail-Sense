package com.kylecorry.trail_sense.shared.canvas

import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyOf
import com.kylecorry.lynx.anyPair
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.jupiter.api.Test

/** Subdivision of independent line segments, including horizontal, vertical and zero-length segments. */
class LineInterpolatorPropertyTest {

    private data class Point(val x: Float, val y: Float, val z: Float) {
        // Allow for rounding when calculating an endpoint from a float step.
        fun isNear(other: Point): Boolean {
            return abs(x - other.x) < 0.001f && abs(y - other.y) < 0.001f && abs(z - other.z) < 0.001f
        }
    }

    private data class Segment(val start: Point, val end: Point) {
        val displacement get() = Point(end.x - start.x, end.y - start.y, end.z - start.z)
        val length get() = hypot(end.x - start.x, end.y - start.y)
        val xy = listOf(start.x, start.y, end.x, end.y)
        val z = listOf(start.z, end.z)
    }

    // Small integer coordinates favor repeated points and exact multiples of the spacing.
    private fun anyPoint() = anyValue {
        Point(
            x = anyInt(-10, 10).value.toFloat(),
            y = anyInt(-10, 10).value.toFloat(),
            z = anyInt(-50, 50).value.toFloat()
        )
    }

    private fun anySegment() = anyValue { Segment(anyPoint().value, anyPoint().value) }

    private fun subdivide(segments: List<Segment>, spacing: Float): List<Segment> {
        val xy = mutableListOf<Float>()
        val z = mutableListOf<Float>()
        LineInterpolator().increaseResolution(
            line = segments.flatMap { it.xy },
            lineOutput = xy,
            minSpacing = spacing,
            z = segments.flatMap { it.z },
            zOutput = z
        )
        require(xy.size == z.size * 2 && z.size % 2 == 0)
        fun point(i: Int) = Point(xy[2 * i], xy[2 * i + 1], z[i])
        return (z.indices step 2).map { Segment(point(it), point(it + 1)) }
    }

    private fun anySubdivision() = anyPair(anySegment(), anyOf(0.5f, 1f, 2f, 5f))

    @Test
    fun `pieces join end to end from the original start to the original finish`() {
        checkThat(anySubdivision()).satisfies { segment, spacing ->
            val pieces = subdivide(listOf(segment), spacing)
            pieces.first().start.isNear(segment.start) &&
                pieces.last().end.isNear(segment.end) &&
                pieces.zipWithNext().all { (a, b) -> a.end == b.start }
        }
    }

    @Test
    fun `every piece advances by the same amount in x, y and elevation`() {
        checkThat(anySubdivision()).satisfies { segment, spacing ->
            val pieces = subdivide(listOf(segment), spacing)
            val step = pieces.first().displacement
            pieces.all { it.displacement.isNear(step) }
        }
    }

    @Test
    fun `subdivision fits as many pieces as the minimum spacing allows`() {
        checkThat(anySubdivision()).satisfies { segment, spacing ->
            val pieces = subdivide(listOf(segment), spacing)
            // A short input must stay whole. Float endpoints can round just below the minimum.
            val respectsSpacing = pieces.size == 1 || pieces.all { it.length >= spacing - 0.001f }
            val anotherPieceWouldFit = (pieces.size + 1) * spacing <= segment.length
            respectsSpacing && !anotherPieceWouldFit
        }
    }

    @Test
    fun `subdividing multiple segments never connects them across gaps`() {
        checkThat(anyList(anySegment(), 2..5)).satisfies { segments ->
            val together = subdivide(segments, 1f)
            val separately = segments.flatMap { subdivide(listOf(it), 1f) }
            together == separately
        }
    }
}

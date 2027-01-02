package com.kylecorry.trail_sense.shared.canvas

import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.sol.math.geometry.Rectangle
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class LineClipperTest {

    private val clipper = LineClipper()

    // Pixels are measured down from the top, so a pixel y of 0 sits at the rectangle's top
    private val bounds = Rectangle(0f, 100f, 100f, 0f)

    @Test
    fun `reuses segments for separate visible paths`() {
        val paths = listOf(
            listOf(PixelCoordinate(10f, 12f), PixelCoordinate(50f, 51f)),
            listOf(PixelCoordinate(65f, 20f), PixelCoordinate(95f, 60f))
        )
        val buffer = FloatArray(8)
        val segments = clipper.clipPaths(paths, bounds, buffer)
        assertSame(buffer, segments)
        assertLines(paths.flatMap { clip(it) }, segments.toList())
    }

    @Test
    fun `path batch matches clipping across edges and repeated pixels`() {
        val line = listOf(PixelCoordinate(10f, 10f), PixelCoordinate(10.1f, 10.1f), PixelCoordinate(90f, 85f))
        val crossing = listOf(PixelCoordinate(40f, -20f), PixelCoordinate(40f, 120f))
        val paths = listOf(emptyList(), line, crossing)
        assertLines(clip(line), clipper.clipPaths(listOf(line), bounds).toList())
        assertLines(paths.flatMap { clip(it) }, clipper.clipPaths(paths, bounds).toList())
    }

    @Test
    fun `produces no lines for fewer than two points`() {
        assertLines(emptyList(), clip(emptyList()))
        assertLines(emptyList(), clip(listOf(PixelCoordinate(10f, 10f))))
    }

    @Test
    fun `keeps lines that are fully inside`() {
        val lines = clip(listOf(PixelCoordinate(10f, 10f), PixelCoordinate(50f, 50f)))

        assertLines(listOf(10f, 10f, 50f, 50f), lines)
    }

    @Test
    fun `emits one line per segment`() {
        val lines = clip(
            listOf(
                PixelCoordinate(10f, 10f),
                PixelCoordinate(50f, 50f),
                PixelCoordinate(80f, 20f)
            )
        )

        assertLines(listOf(10f, 10f, 50f, 50f, 50f, 50f, 80f, 20f), lines)
    }

    @Test
    fun `offsets lines by the origin`() {
        val lines = clip(
            listOf(PixelCoordinate(10f, 10f), PixelCoordinate(50f, 50f)),
            origin = PixelCoordinate(5f, 5f)
        )

        assertLines(listOf(5f, 5f, 45f, 45f), lines)
    }

    @Test
    fun `removes lines that are fully outside`() {
        val lines = clip(listOf(PixelCoordinate(200f, 10f), PixelCoordinate(300f, 50f)))

        assertLines(emptyList(), lines)
    }

    @Test
    fun `clips lines that leave the bounds`() {
        val lines = clip(listOf(PixelCoordinate(50f, 50f), PixelCoordinate(150f, 50f)))

        assertLines(listOf(50f, 50f, 100f, 50f), lines)
    }

    @Test
    fun `clips lines that enter the bounds`() {
        val lines = clip(listOf(PixelCoordinate(150f, 50f), PixelCoordinate(50f, 50f)))

        assertLines(listOf(100f, 50f, 50f, 50f), lines)
    }

    @Test
    fun `clips lines that pass through the bounds`() {
        val lines = clip(listOf(PixelCoordinate(-50f, 50f), PixelCoordinate(150f, 50f)))

        assertLines(listOf(0f, 50f, 100f, 50f), lines)
    }

    @Test
    fun `preserves direction of lines that pass through the bounds in reverse`() {
        val lines = clip(listOf(PixelCoordinate(150f, 50f), PixelCoordinate(-50f, 50f)))

        assertLines(listOf(100f, 50f, 0f, 50f), lines)
    }

    @Test
    fun `clips nearly vertical lines that pass through the bounds`() {
        val lines = clip(
            listOf(PixelCoordinate(754.07f, -234f), PixelCoordinate(754.071f, 6725f)),
            bounds = Rectangle(0f, 2600f, 1180f, 0f)
        )

        assertLines(listOf(754.07f, 0f, 754.07f, 2600f), lines)
    }

    @Test
    fun `skips repeated points`() {
        val lines = clip(
            listOf(
                PixelCoordinate(10f, 10f),
                PixelCoordinate(10f, 10f),
                PixelCoordinate(50f, 50f)
            )
        )

        assertLines(listOf(10f, 10f, 50f, 50f), lines)
    }

    @Test
    fun `skips points that are na n`() {
        val lines = clip(
            listOf(
                PixelCoordinate(10f, 10f),
                PixelCoordinate(Float.NaN, 20f),
                PixelCoordinate(50f, 50f)
            )
        )

        assertLines(listOf(10f, 10f, 50f, 50f), lines)
    }

    @Test
    fun `removes lines that wrap when requested`() {
        // A line from far off the right of the screen to far off the left is behind the camera
        val points = listOf(PixelCoordinate(300f, 50f), PixelCoordinate(-200f, 50f))

        assertLines(emptyList(), clip(points, preventLineWrapping = true))
    }

    @Test
    fun `keeps wrapping lines by default`() {
        val points = listOf(PixelCoordinate(300f, 50f), PixelCoordinate(-200f, 50f))

        assertLines(listOf(100f, 50f, 0f, 50f), clip(points))
    }

    @Test
    fun `simplifies lines with the RDP filter`() {
        val points = listOf(
            PixelCoordinate(10f, 10f),
            PixelCoordinate(30f, 30f),
            PixelCoordinate(50f, 50f)
        )

        // Without the filter the collinear midpoint is kept
        assertLines(listOf(10f, 10f, 30f, 30f, 30f, 30f, 50f, 50f), clip(points))

        assertLines(listOf(10f, 10f, 50f, 50f), clip(points, rdpFilterEpsilon = 1f))
    }

    @Test
    fun `interpolates Z values for lines that are inside`() {
        val zOutput = mutableListOf<Float>()
        clip(
            listOf(PixelCoordinate(10f, 10f), PixelCoordinate(50f, 50f)),
            zValues = listOf(0f, 10f),
            zOutput = zOutput
        )

        assertLines(listOf(0f, 10f), zOutput)
    }

    @Test
    fun `interpolates Z values at the clipped point`() {
        val zOutput = mutableListOf<Float>()
        // Half of this line is inside the bounds, so the clipped end is halfway between the z values
        clip(
            listOf(PixelCoordinate(50f, 50f), PixelCoordinate(150f, 50f)),
            zValues = listOf(0f, 10f),
            zOutput = zOutput
        )

        assertLines(listOf(0f, 5f), zOutput)
    }

    @Test
    fun `interpolates Z values in travel direction when both ends are clipped`() {
        val zOutput = mutableListOf<Float>()
        val lines = clip(
            listOf(PixelCoordinate(150f, 50f), PixelCoordinate(-50f, 50f)),
            zValues = listOf(0f, 20f),
            zOutput = zOutput
        )

        assertLines(listOf(100f, 50f, 0f, 50f), lines)
        assertLines(listOf(5f, 15f), zOutput)
    }

    private fun clip(
        pixels: List<PixelCoordinate>,
        bounds: Rectangle = this.bounds,
        origin: PixelCoordinate = PixelCoordinate(0f, 0f),
        preventLineWrapping: Boolean = false,
        rdpFilterEpsilon: Float? = null,
        zValues: List<Float>? = null,
        zOutput: MutableList<Float>? = null
    ): List<Float> {
        val output = mutableListOf<Float>()
        clipper.clip(
            pixels,
            bounds,
            output,
            origin,
            preventLineWrapping,
            rdpFilterEpsilon,
            zValues,
            zOutput
        )
        return output
    }

    private fun assertLines(expected: List<Float>, actual: List<Float>) {
        assertEquals(expected.size, actual.size, "Expected $expected but was $actual")
        expected.zip(actual).forEach { (e, a) ->
            assertEquals(e, a, 0.001f, "Expected $expected but was $actual")
        }
    }
}

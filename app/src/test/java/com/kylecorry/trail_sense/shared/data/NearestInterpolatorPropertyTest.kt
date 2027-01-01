package com.kylecorry.trail_sense.shared.data

import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.lynx.anyFloat
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test

/**
 * Filling a missing pixel from the nearest pixel which has a value.
 * Generated: a few known pixels scattered among unknown ones, a point to fill, and how far to search.
 */
class NearestInterpolatorPropertyTest {

    private data class Pixel(val x: Int, val y: Int)

    private data class PixelSearch(val known: List<Pixel>, val point: PixelCoordinate, val radius: Int) {

        /** Whether the search can reach the pixel: a square around the pixel closest to the point */
        fun reaches(pixel: Pixel): Boolean {
            return abs(pixel.x - point.x.roundToInt()) <= radius && abs(pixel.y - point.y.roundToInt()) <= radius
        }

        fun distanceSquared(pixel: Pixel): Float {
            val dx = pixel.x - point.x
            val dy = pixel.y - point.y
            return dx * dx + dy * dy
        }
    }

    private fun anyPixel() = anyValue { Pixel(anyInt(-10, 10).value, anyInt(-10, 10).value) }

    private fun anyPixelSearch() = anyValue {
        PixelSearch(
            known = anyList(anyPixel(), 0..6).value.distinct(),
            point = PixelCoordinate(anyFloat(-10f, 10f).value, anyFloat(-10f, 10f).value),
            radius = anyInt(0, 25).value
        )
    }

    // Each known pixel holds its index, and unknown pixels are a mix of the two ways of saying so
    private fun PixelSearch.valueAt(x: Int, y: Int): Float? {
        val index = known.indexOf(Pixel(x, y))
        return when {
            index >= 0 -> index.toFloat()
            (x + y) % 2 == 0 -> Float.NaN
            else -> null
        }
    }

    @Test
    fun `the value comes from the closest known pixel within reach`() {
        checkThat(anyPixelSearch()).satisfies { case ->
            val value = runBlocking {
                NearestInterpolator(case.radius).interpolate(case.point) { x, y -> case.valueAt(x, y) }
            }

            val closest = case.known.filter { case.reaches(it) }.minOfOrNull { case.distanceSquared(it) }
            val actual = value?.let { case.distanceSquared(case.known[it.toInt()]) }
            actual == closest
        }
    }
}

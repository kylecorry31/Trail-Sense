package com.kylecorry.trail_sense.shared.data

import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseFloat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.everySample
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Filling a missing pixel from the nearest pixel which has a value.
 * Generated: a few known pixels scattered among unknown ones, a point to fill, and how far to search.
 */
class NearestInterpolatorPropertyTest {

    private data class Pixel(val x: Int, val y: Int)

    private data class Case(val known: List<Pixel>, val point: PixelCoordinate, val radius: Int) {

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

    private fun Random.case(): Case {
        return Case(
            known = List(edgeCaseInt(0..6)) { Pixel(edgeCaseInt(-10..10), edgeCaseInt(-10..10)) }.distinct(),
            point = PixelCoordinate(edgeCaseFloat(-10f, 10f), edgeCaseFloat(-10f, 10f)),
            radius = edgeCaseInt(0..25)
        )
    }

    // Each known pixel holds its index, and unknown pixels are a mix of the two ways of saying so
    private fun Case.valueAt(x: Int, y: Int): Float? {
        val index = known.indexOf(Pixel(x, y))
        return when {
            index >= 0 -> index.toFloat()
            (x + y) % 2 == 0 -> Float.NaN
            else -> null
        }
    }

    @Test
    fun `the value comes from the closest known pixel within reach`() {
        checkThat(everySample { case() }).satisfies { case ->
            val value = runBlocking {
                NearestInterpolator(case.radius).interpolate(case.point) { x, y -> case.valueAt(x, y) }
            }

            val closest = case.known.filter { case.reaches(it) }.minOfOrNull { case.distanceSquared(it) }
            val actual = value?.let { case.distanceSquared(case.known[it.toInt()]) }
            actual == closest
        }
    }
}

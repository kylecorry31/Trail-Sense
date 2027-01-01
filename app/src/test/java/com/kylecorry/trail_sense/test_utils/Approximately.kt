package com.kylecorry.trail_sense.test_utils

import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.math.arithmetic.Arithmetic
import kotlin.math.IEEErem

/** Comparisons within a tolerance for values which Sol's Arithmetic does not cover */
object Approximately {

    fun equal(a: List<Float>, b: List<Float>, tolerance: Float): Boolean {
        return a.size == b.size && a.indices.all { Arithmetic.isCloseTo(a[it], b[it], tolerance) }
    }

    fun equal(a: Vector2, b: Vector2, tolerance: Float): Boolean {
        return Arithmetic.isCloseTo(a.x, b.x, tolerance) && Arithmetic.isCloseTo(a.y, b.y, tolerance)
    }

    // Longitudes on either side of the antimeridian, such as 179 and -179, are close
    fun equalLongitudes(a: Double, b: Double, tolerance: Double): Boolean {
        return Arithmetic.isCloseTo((a - b).IEEErem(360.0), 0.0, tolerance)
    }
}

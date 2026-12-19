package com.kylecorry.trail_sense.shared.dem

import android.util.Size
import com.kylecorry.sol.math.MathExtensions.toDegrees
import com.kylecorry.sol.math.arithmetic.Arithmetic
import com.kylecorry.sol.math.arithmetic.Arithmetic.wrap
import com.kylecorry.sol.math.trigonometry.Trigonometry.cosDegrees
import com.kylecorry.sol.science.geology.CoordinateBounds
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.tan

fun getSlopeAngle(
    dx: Float,
    dy: Float,
    zFactor: Float = 1f
): Float {
    return atan(zFactor * hypot(dx, dy))
}

internal class SlopeThreshold(private val degrees: Float) {
    private val squared = tan(Math.toRadians(degrees.toDouble())).let { (it * it).toFloat() }
    private val tolerance = 16 * Math.ulp(squared)

    fun compare(dx: Float, dy: Float, magnitudeSquared: Float): Int {
        val delta = magnitudeSquared - squared
        if (delta < -tolerance) return -1
        if (delta > tolerance) return 1
        // WHY: Near a color boundary, rounding a squared gradient can disagree with the displayed angle.
        return getSlopeAngle(dx, dy).toDegrees().compareTo(degrees)
    }
}

fun getSlopeAspect(dx: Float, dy: Float): Float {
    var aspectRad = 0f
    if (!Arithmetic.isZero(dx)) {
        aspectRad = wrap(atan2(dy, -dx), 0f, 2 * PI.toFloat())
    } else {
        if (dy > 0) {
            aspectRad = PI.toFloat() / 2
        } else if (dy < 0) {
            aspectRad = 3 * PI.toFloat() / 2
        }
    }
    return aspectRad
}

fun getElevationTileSize(resolution: Double, bounds: CoordinateBounds): Size {
    val cells = bounds.widthDegrees() / resolution
    val size = when {
        cells <= 24 -> 64
        cells <= 48 -> 128
        else -> 192
    }
    return Size(size, size)
}

fun getCellSizeX(resolution: Double, bounds: CoordinateBounds): Double {
    return resolution * 111319.5 * cosDegrees(bounds.center.latitude)
}

fun getCellSizeY(resolution: Double): Double {
    return resolution * 111319.5
}

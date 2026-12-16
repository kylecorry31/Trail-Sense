package com.kylecorry.trail_sense.shared.data

import com.kylecorry.andromeda.bitmaps.FloatBitmap
import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.sol.math.algebra.Algebra
import com.kylecorry.sol.math.arithmetic.Arithmetic
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

interface PixelInterpolator {
    suspend fun interpolate(
        pixel: PixelCoordinate,
        getValue: suspend (x: Int, y: Int) -> Float?
    ): Float?
}

class NearestInterpolator(private val maxSearchRadius: Int = 10) : PixelInterpolator {
    override suspend fun interpolate(
        pixel: PixelCoordinate,
        getValue: suspend (x: Int, y: Int) -> Float?
    ): Float? {
        val x = pixel.x
        val y = pixel.y
        val xInt = x.roundToInt()
        val yInt = y.roundToInt()

        var bestValue: Float? = null
        var bestDist = Float.MAX_VALUE

        suspend fun process(cx: Int, cy: Int) {
            val value = getValue(cx, cy)
            if (value == null || value.isNaN()) {
                return
            }
            val dx = (cx - x)
            val dy = (cy - y)
            val dist = dx * dx + dy * dy
            if (dist < bestDist) {
                bestDist = dist
                bestValue = value
            }
        }

        for (r in 0..maxSearchRadius) {
            if (r == 0) {
                process(xInt, yInt)
            } else {
                val left = xInt - r
                val right = xInt + r
                val top = yInt - r
                val bottom = yInt + r

                for (cx in left..right) {
                    process(cx, top)
                    process(cx, bottom)
                }
                for (cy in (top + 1) until bottom) {
                    process(left, cy)
                    process(right, cy)
                }
            }
            if (bestValue != null) {
                return bestValue
            }
        }

        return bestValue
    }
}

class BilinearInterpolator : PixelInterpolator {
    override suspend fun interpolate(
        pixel: PixelCoordinate,
        getValue: suspend (x: Int, y: Int) -> Float?
    ): Float? {
        val xFloor = pixel.x.toInt()
        val yFloor = pixel.y.toInt()
        val xCeil = xFloor + 1
        val yCeil = yFloor + 1
        val x1y1 = getValue(xFloor, yFloor)
        val x1y2 = getValue(xFloor, yCeil)
        val x2y1 = getValue(xCeil, yFloor)
        val x2y2 = getValue(xCeil, yCeil)

        if (x1y1 == null || x1y2 == null || x2y1 == null || x2y2 == null ||
            x1y1.isNaN() ||
            x1y2.isNaN() ||
            x2y1.isNaN() ||
            x2y2.isNaN()
        ) {
            return null
        }

        val x1y1Weight = (xCeil - pixel.x) * (yCeil - pixel.y)
        val x1y2Weight = (xCeil - pixel.x) * (pixel.y - yFloor)
        val x2y1Weight = (pixel.x - xFloor) * (yCeil - pixel.y)
        val x2y2Weight = (pixel.x - xFloor) * (pixel.y - yFloor)
        return x1y1 * x1y1Weight + x1y2 * x1y2Weight + x2y1 * x2y1Weight + x2y2 * x2y2Weight
    }
}

class BicubicInterpolator : PixelInterpolator {
    private val rowVals = FloatArray(4)
    private val xWeights = FloatArray(4)
    private val yWeights = FloatArray(4)

    /**
     * Interpolates every channel of a pixel, starting at [destOffset] of [dest].
     * @return false if the pixel is too close to the edge or to missing data, in which case [dest] may be partly written
     */
    fun interpolate(bitmap: FloatBitmap, x: Float, y: Float, dest: FloatArray, destOffset: Int): Boolean {
        val left = floor(x).toInt() - 1
        val top = floor(y).toInt() - 1
        if (left !in 0..bitmap.width - 4 || top !in 0..bitmap.height - 4) {
            return false
        }

        for (i in 0 until 4) {
            xWeights[i] = cubic(x - (left + i))
            yWeights[i] = cubic(y - (top + i))
        }

        for (channel in 0 until bitmap.channels) {
            var result = 0f
            for (i in 0 until 4) {
                var rowValue = 0f
                for (j in 0 until 4) {
                    rowValue += bitmap.get(left + j, top + i, channel) * xWeights[j]
                }
                result += rowValue * yWeights[i]
            }
            if (result.isNaN()) {
                return false
            }
            dest[destOffset + channel] = result
        }
        return true
    }

    private fun cubic(t: Float): Float {
        val tAbs = abs(t)
        return when {
            tAbs <= 1f -> Algebra.polynomial(tAbs.toDouble(), 1.0, 0.0, -2.5, 1.5).toFloat()
            tAbs <= 2f -> Algebra.polynomial(tAbs.toDouble(), 2.0, -4.0, 2.5, -0.5).toFloat()
            else -> 0f
        }
    }

    override suspend fun interpolate(
        pixel: PixelCoordinate,
        getValue: suspend (x: Int, y: Int) -> Float?
    ): Float? {
        val x = pixel.x
        val y = pixel.y

        val xInt = floor(x).toInt()
        val yInt = floor(y).toInt()

        val fx = x - xInt
        val fy = y - yInt

        for (i in 0 until 4) {
            var value = 0f
            for (j in 0 until 4) {
                val currentX = xInt + j - 1
                val currentY = yInt + i - 1
                val pixelValue = getValue(currentX, currentY)
                    ?: return null

                if (pixelValue.isNaN()) {
                    return null
                }

                value += pixelValue * cubic(fx - (j - 1).toFloat())
            }
            rowVals[i] = value
        }

        var result = 0f
        for (i in 0 until 4) {
            result += rowVals[i] * cubic(fy - (i - 1).toFloat())
        }

        return result
    }
}

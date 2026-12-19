package com.kylecorry.trail_sense.shared.dem

import com.kylecorry.andromeda.bitmaps.FloatBitmap
import kotlin.math.sqrt

class ElevationSampler internal constructor(bitmap: FloatBitmap, distance: Int) {
    private val data = bitmap.data
    private val channels = bitmap.channels
    private val stride = bitmap.width * channels
    private val dx = distance * channels
    private val dy = distance * stride

    operator fun invoke(x: Int, y: Int): Float = data[y * stride + x * channels]

    fun ruggedness(x: Int, y: Int, horizontal: Double, vertical: Double, diagonal: Double): Float {
        val index = y * stride + x * channels
        val center = data[index]
        fun squaredDifference(offset: Int, spacing: Double): Float {
            val difference = ((data[index + offset] - center) / spacing).toFloat()
            return difference * difference
        }
        val sum = squaredDifference(-dy - dx, diagonal) +
                squaredDifference(-dy, vertical) +
                squaredDifference(-dy + dx, diagonal) +
                squaredDifference(-dx, horizontal) +
                squaredDifference(dx, horizontal) +
                squaredDifference(dy - dx, diagonal) +
                squaredDifference(dy, vertical) +
                squaredDifference(dy + dx, diagonal)
        return sqrt(sum)
    }
}

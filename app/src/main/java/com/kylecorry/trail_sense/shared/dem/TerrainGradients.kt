package com.kylecorry.trail_sense.shared.dem

import com.kylecorry.andromeda.bitmaps.FloatBitmap

internal class TerrainGradients(
    elevations: FloatBitmap,
    private val cellSizeX: Double,
    private val cellSizeY: Double,
    private val distance: Int
) {
    private val width = elevations.width - 2 * distance
    private val values = FloatArray(width * (elevations.height - 2 * distance) * 2)

    init {
        val data = elevations.data
        val channels = elevations.channels
        val stride = elevations.width * channels
        val dx = distance * channels
        val dy = distance * stride
        val scaleX = 8 * distance * cellSizeX
        val scaleY = 8 * distance * cellSizeY
        var index = 0
        for (y in distance until elevations.height - distance) {
            var center = y * stride + dx
            repeat(width) {
                val a = data[center - dy - dx]
                val b = data[center - dy]
                val c = data[center - dy + dx]
                val d = data[center - dx]
                val f = data[center + dx]
                val g = data[center + dy - dx]
                val h = data[center + dy]
                val i = data[center + dy + dx]
                values[index++] = (((c + 2 * f + i) - (a + 2 * d + g)) / scaleX).toFloat()
                values[index++] = (((g + 2 * h + i) - (a + 2 * b + c)) / scaleY).toFloat()
                center += channels
            }
        }
    }

    fun matches(x: Double, y: Double, neighborDistance: Int): Boolean {
        return cellSizeX == x && cellSizeY == y && distance == neighborDistance
    }

    inline fun <T> sample(x: Int, y: Int, transform: (dx: Float, dy: Float) -> T): T {
        val offset = ((y - distance) * width + x - distance) * 2
        return transform(values[offset], values[offset + 1])
    }
}

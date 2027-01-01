package com.kylecorry.trail_sense.tools.astronomy.map_layers

/**
 * Values for every pixel of a tile, and one past the right and bottom edges, which are only set every [spacing] pixels
 * and filled in linearly.
 */
internal class SampledPixels(width: Int, height: Int, private val spacing: Int) {
    private val columns = width / spacing + 2
    private val samples = DoubleArray(columns * (height / spacing + 2))

    /**
     * @param column a multiple of the spacing
     * @param row a multiple of the spacing
     */
    fun set(column: Int, row: Int, value: Double) {
        samples[row / spacing * columns + column / spacing] = value
    }

    fun get(column: Int, row: Int): Double {
        val index = row / spacing * columns + column / spacing
        val x = (column % spacing).toDouble() / spacing
        val y = (row % spacing).toDouble() / spacing
        val top = samples[index] + x * (samples[index + 1] - samples[index])
        val bottomIndex = index + columns
        val bottom = samples[bottomIndex] + x * (samples[bottomIndex + 1] - samples[bottomIndex])
        return top + y * (bottom - top)
    }
}

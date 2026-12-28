package com.kylecorry.trail_sense.shared.map_layers.tiles

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.sin
import kotlin.math.tanh

/**
 * The exact locations of the centers of a tile's pixels.
 *
 * @param extra the number of pixels to add past the right and bottom edges
 */
class TilePixelGrid(tile: Tile, extra: Int = 0) {
    val width = tile.size.width + extra
    val height = tile.size.height + extra

    /**
     * The longitude a pixel covers, in radians. Multiply by the cosine of the latitude to get the angle on the ground.
     */
    val pixelAngle = getPixelAngle(tile)

    val sinLongitudes = DoubleArray(width) { sin(getLongitude(tile, it)) }
    val cosLongitudes = DoubleArray(width) { cos(getLongitude(tile, it)) }
    val sinLatitudes = DoubleArray(height) { tanh(getMercatorY(tile, it)) }
    val cosLatitudes = DoubleArray(height) { 1 / cosh(getMercatorY(tile, it)) }

    private fun getLongitude(tile: Tile, column: Int): Double {
        return (tile.x.toDouble() * tile.size.width + column + 0.5) * pixelAngle - PI
    }

    private fun getMercatorY(tile: Tile, row: Int): Double {
        val worldHeight = tile.size.height.toDouble() * (1 shl tile.z)
        return PI * (1 - 2 * (tile.y.toDouble() * tile.size.height + row + 0.5) / worldHeight)
    }

    companion object {
        /**
         * @return the longitude a pixel covers, in radians
         */
        fun getPixelAngle(tile: Tile): Double {
            return 2 * PI / (tile.size.width.toDouble() * (1 shl tile.z))
        }

        /**
         * @return an angle on the ground that no part of the tile is farther than from its center, in degrees
         */
        fun getMaxDegreesFromCenter(tile: Tile): Double {
            val bounds = tile.getBounds()
            return (bounds.widthDegrees() + bounds.heightDegrees()) / 2
        }
    }
}

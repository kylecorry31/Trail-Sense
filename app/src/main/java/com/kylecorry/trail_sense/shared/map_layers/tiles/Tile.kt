package com.kylecorry.trail_sense.shared.map_layers.tiles

import android.util.Size
import com.kylecorry.sol.math.arithmetic.Arithmetic.power
import com.kylecorry.sol.math.trigonometry.Trigonometry.cosDegrees
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.sinh

data class Tile(
    val x: Int, val y: Int, val z: Int, val size: Size = Size(
        TileMath.WORLD_TILE_SIZE,
        TileMath.WORLD_TILE_SIZE
    )
) {

    fun getCenter(): Coordinate {
        return getBounds().center
    }

    fun getResolution(latitude: Double = getCenter().latitude): Double {
        val c = 40075016.686
        return (c * cosDegrees(latitude)) / (size.width * power(2, z))
    }

    fun getBounds(): CoordinateBounds {
        val n = 1 shl z
        val lonMin = x / n.toDouble() * 360.0 - 180.0
        val lonMax = (x + 1) / n.toDouble() * 360.0 - 180.0

        val latRadMin = atan(sinh(PI * (1 - 2 * (y + 1).toDouble() / n)))
        val latRadMax = atan(sinh(PI * (1 - 2 * y.toDouble() / n)))

        val latMin = Math.toDegrees(latRadMin)
        val latMax = Math.toDegrees(latRadMax)

        return if (lonMax <= 180) {
            CoordinateBounds(latMax, lonMax, latMin, lonMin)
        } else {
            CoordinateBounds(latMax, lonMax - 360, latMin, lonMin - 360)
        }
    }

    fun getNeighbor(dx: Int, dy: Int): Tile {
        if (dx == 0 && dy == 0) {
            return this
        }

        val n = 1 shl z
        val newX = (x + dx + n) % n
        val newY = (y + dy + n) % n
        return Tile(newX, newY, z, size)
    }

    fun getParent(): Tile? {
        if (z == 0) {
            return null
        }
        return Tile(x / 2, y / 2, z - 1, size)
    }

    fun getChildren(): List<Tile> {
        val childZ = z + 1
        val childX = x * 2
        val childY = y * 2
        return listOf(
            Tile(childX, childY, childZ, size),
            Tile(childX + 1, childY, childZ, size),
            Tile(childX, childY + 1, childZ, size),
            Tile(childX + 1, childY + 1, childZ, size)
        )
    }
}

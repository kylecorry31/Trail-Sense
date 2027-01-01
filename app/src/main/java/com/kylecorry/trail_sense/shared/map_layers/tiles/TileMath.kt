package com.kylecorry.trail_sense.shared.map_layers.tiles

import android.util.Log
import com.kylecorry.sol.math.MathExtensions.real
import com.kylecorry.sol.math.arithmetic.Arithmetic
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sinh
import kotlin.math.tan

object TileMath {

    fun getTiles(
        bounds: CoordinateBounds,
        zoom: Int,
        previous: List<Tile> = emptyList()
    ): List<Tile> {
        if (Coordinate.toLongitude(bounds.west) > Coordinate.toLongitude(bounds.east)) {
            val leftBounds = CoordinateBounds(
                bounds.north,
                180.0,
                bounds.south,
                Coordinate.toLongitude(bounds.west)
            )
            val rightBounds = CoordinateBounds(
                bounds.north,
                Coordinate.toLongitude(bounds.east),
                bounds.south,
                -180.0
            )
            val left = getTiles(leftBounds, zoom)
            val right = getTiles(rightBounds, zoom)
            if (left.isEmpty() || right.isEmpty()) return emptyList()
            val firstColumn = left.first().x
            return if (right.last().x < firstColumn) left + right else left + right.takeWhile { it.x < firstColumn }
        }

        val southWest = getTile(bounds.south, bounds.west, zoom)
        val northEast = getTile(bounds.north, bounds.east, zoom)

        val n = 1 shl zoom
        val xMin = southWest.x.coerceAtMost(n - 1)
        val xMax = northEast.x.coerceAtMost(n - 1)
        val yMin = northEast.y.coerceAtMost(n - 1)
        val yMax = southWest.y.coerceAtMost(n - 1)

        if (xMax - xMin > 100 || yMax - yMin > 100) {
            return emptyList()
        }

        val left = min(xMin, xMax)
        val right = max(xMin, xMax)
        val top = min(yMin, yMax)
        val bottom = max(yMin, yMax)
        val count = (right - left + 1) * (bottom - top + 1)
        if (previous.size == count && previous.first().matches(left, top, zoom) &&
            previous.last().matches(right, bottom, zoom)
        ) {
            return previous
        }

        val tiles = ArrayList<Tile>(count)
        for (x in left..right) {
            for (y in top..bottom) {
                tiles.add(Tile(x, y, zoom))
            }
        }
        return tiles
    }

    private fun Tile.matches(column: Int, row: Int, zoom: Int): Boolean {
        return x == column && y == row && z == zoom
    }

    fun snapToTiles(
        bounds: CoordinateBounds,
        zoom: Int,
        maxZoom: Int = 20,
        growBy: Int = 0
    ): CoordinateBounds {
        val actualZoom = zoom.coerceAtMost(maxZoom)
        val northWestTile =
            getTile(bounds.north, bounds.west, actualZoom).getNeighbor(-growBy, -growBy)
                .getBounds()
        val southEastTile =
            getTile(bounds.south, bounds.east, actualZoom).getNeighbor(growBy, growBy)
                .getBounds()
        return CoordinateBounds(
            northWestTile.north,
            southEastTile.east,
            southEastTile.south,
            northWestTile.west
        )
    }

    fun getTile(lat: Double, lon: Double, zoom: Int): Tile {
        val latRad = Math.toRadians(lat.coerceIn(MIN_LATITUDE, MAX_LATITUDE))
        val n = 1 shl zoom
        val x = ((lon + 180.0) / 360.0 * n).toInt()
        val y = ((1.0 - ln(tan(latRad) + 1 / cos(latRad)) / PI) / 2.0 * n).toInt()
        return Tile(x.coerceIn(0, n - 1), y.coerceIn(0, n - 1), zoom)
    }

    private const val CACHED_ZOOM = 6
    private val rowLatitudes = DoubleArray((1 shl CACHED_ZOOM) + 1) {
        calculateLatitude(it.toDouble(), CACHED_ZOOM)
    }

    /**
     * @param y the distance from the top of the world, in tiles
     */
    fun getLatitude(y: Double, zoom: Int): Double {
        if (zoom in 0..CACHED_ZOOM) {
            val row = y * (1 shl (CACHED_ZOOM - zoom))
            val index = row.toInt()
            if (index in rowLatitudes.indices && index.toDouble() == row) return rowLatitudes[index]
        }
        return calculateLatitude(y, zoom)
    }

    private fun calculateLatitude(y: Double, zoom: Int): Double {
        return Math.toDegrees(atan(sinh(PI * (1 - 2 * y / (1 shl zoom)))))
    }

    fun getZoomLevel(coordinate: Coordinate, resolution: Float): Float {
        if (Arithmetic.isZero(resolution)) {
            println("TileMath - resolution is 0")
        }

        val latitude = coordinate.latitude.coerceIn(MIN_LATITUDE, MAX_LATITUDE)
        val earthCircumference = WEB_MERCATOR_RADIUS * 2 * PI
        val sourceResolution =
            earthCircumference * cos(Math.toRadians(latitude)) / WORLD_TILE_SIZE
        return log2(sourceResolution / resolution).toFloat().real(1f)

    }

    private const val MIN_LATITUDE = -85.05112878
    private const val MAX_LATITUDE = 85.05112878
    const val WORLD_TILE_SIZE = 256
    const val WEB_MERCATOR_RADIUS = 6378137.0
}

package com.kylecorry.trail_sense.shared.data

import android.graphics.Bitmap
import android.util.Size
import com.kylecorry.andromeda.bitmaps.FloatBitmap
import com.kylecorry.lynx.anyBoolean
import com.kylecorry.lynx.anyDouble
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.sol.math.arithmetic.Arithmetic
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

/**
 * Reading elevations from a map which is split into tiles. Near a tile edge the value is blended with
 * pixels from the neighboring tile.
 *
 * The map is a 2 x 2 block of tiles. Each tile is 8 x 8 pixels and each pixel is 1 degree, so the block
 * covers 0 to 16 degrees and the seams between tiles are at 8 degrees.
 *
 * The terrain is a flat slope. Interpolation reproduces a flat slope exactly, so any jump or flattening
 * at a seam shows up as a wrong elevation.
 *
 * Generated: the steepness of the slope, the interpolation method, and locations to read.
 */
class GeographicImageSourcePropertyTest {

    private val tileSize = 8

    // Closer than this to the outside of the block there are no pixels to blend with
    private val margin = 2.0

    // WHY: Android classes are stubs in unit tests, so the size of a tile can't be constructed
    private val size = mock<Size>(stubOnly = true) {
        on { width } doReturn tileSize
        on { height } doReturn tileSize
    }

    private data class Slope(val metersPerLongitude: Float, val metersPerLatitude: Float) {
        fun elevationAt(latitude: Double, longitude: Double): Float {
            return (metersPerLongitude * longitude + metersPerLatitude * latitude).toFloat()
        }
    }

    /** @param interpolationOrder 1 is bilinear, 2 is bicubic */
    private data class Terrain(val slope: Slope, val interpolationOrder: Int)

    private data class TerrainSample(val terrain: Terrain, val locations: List<Coordinate>)

    /** A latitude or longitude within the block. Half of them are within a pixel of a seam. */
    private fun anyDegrees() = anyValue {
        val isNearSeam = anyBoolean().value
        if (isNearSeam) {
            anyDouble(tileSize - 1.0, tileSize + 1.0).value
        } else {
            anyDouble(margin, 2 * tileSize - margin).value
        }
    }

    private fun anyTerrain() = anyValue {
        Terrain(
            Slope(anyInt(-100, 100).value.toFloat(), anyInt(-100, 100).value.toFloat()),
            interpolationOrder = anyInt(1, 2).value
        )
    }

    private fun anyTerrainSample() = anyValue {
        TerrainSample(
            anyTerrain().value,
            locations = List(10) { Coordinate(anyDegrees().value, anyDegrees().value) }
        )
    }

    /** One tile, where each pixel has the elevation of the terrain at the center of that pixel */
    private fun tile(west: Int, south: Int, terrain: Terrain): GeographicImageSource {
        val north = south + tileSize
        val east = west + tileSize
        val reader = object : DataImageReader {
            override val channels = 1
            override fun getSize() = size

            override suspend fun getRegion(
                rect: PixelRect,
                config: Bitmap.Config
            ): Pair<FloatBitmap, Boolean> {
                val region = FloatBitmap(rect.width, rect.height, channels)
                for (y in 0 until rect.height) {
                    for (x in 0 until rect.width) {
                        val latitude = north - (rect.top + y + 0.5)
                        val longitude = west + (rect.left + x + 0.5)
                        region.set(x, y, 0, terrain.slope.elevationAt(latitude, longitude))
                    }
                }
                return region to true
            }
        }

        return GeographicImageSource(
            reader,
            CoordinateBounds(north.toDouble(), east.toDouble(), south.toDouble(), west.toDouble()),
            // Enough decimal places that rounding does not move a location
            precision = 10,
            // The value of a pixel is at its center
            valuePixelOffset = 0.5f,
            interpolationOrder = terrain.interpolationOrder
        )
    }

    private fun tiles(terrain: Terrain): List<GeographicImageSource> {
        val southWest = tile(west = 0, south = 0, terrain)
        val southEast = tile(west = tileSize, south = 0, terrain)
        val northWest = tile(west = 0, south = tileSize, terrain)
        val northEast = tile(west = tileSize, south = tileSize, terrain)
        return listOf(southWest, southEast, northWest, northEast)
    }

    /** Within a centimeter, which allows for floating point error */
    private fun isSameElevation(actual: Float, expected: Float): Boolean {
        return Arithmetic.isApproximatelyEqual(actual, expected, tolerance = 0.01f)
    }

    @Test
    fun `a single location has the elevation of the terrain, even next to a seam`() {
        checkThat(anyTerrainSample()).satisfies { case ->
            val tiles = tiles(case.terrain)

            case.locations.all { location ->
                val tile = tiles.first { it.contains(location) }
                val neighbors = tiles - tile

                val actual = runBlocking { tile.read(location, neighbors)[0] }
                val expected = case.terrain.slope.elevationAt(location.latitude, location.longitude)

                isSameElevation(actual, expected)
            }
        }
    }

    @Test
    fun `a grid spanning several tiles has the elevation of the terrain at every point`() {
        checkThat(anyTerrainSample()).satisfies { case ->
            val tiles = tiles(case.terrain)
            val latitudes = case.locations.map { it.latitude }.sorted().toDoubleArray()
            val longitudes = case.locations.map { it.longitude }.sorted().toDoubleArray()
            val grid = FloatBitmap(longitudes.size, latitudes.size, 1)

            runBlocking {
                tiles.forEach { tile -> tile.read(latitudes, longitudes, grid) { tiles - tile } }
            }

            latitudes.indices.all { y ->
                longitudes.indices.all { x ->
                    val expected = case.terrain.slope.elevationAt(latitudes[y], longitudes[x])
                    isSameElevation(grid.get(x, y, 0), expected)
                }
            }
        }
    }
}

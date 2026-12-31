package com.kylecorry.trail_sense.shared.map_layers.tiles

import android.util.Size
import com.kylecorry.lynx.edgeDouble
import com.kylecorry.lynx.edgeInt
import com.kylecorry.lynx.forRandom
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.test_utils.coordinate
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import kotlin.math.min
import kotlin.random.Random

/**
 * Converting between locations and web map tiles.
 * Generated: locations, zoom levels and areas, including areas crossing the antimeridian.
 */
class TileMathPropertyTest {

    // Web maps do not extend to the poles
    private val maxLatitude = 85.05

    // The smallest area generated, and how far inside its edges the test points are, in degrees.
    // Points exactly on an edge can land just outside the area through rounding.
    private val minSize = 0.001
    private val inset = 0.000001

    // WHY: Android classes are stubs in unit tests, so the default tile size can't be constructed
    private val size = mock<Size>(stubOnly = true)

    // An area to cover with tiles, and some points known to be inside it
    private data class Area(val bounds: CoordinateBounds, val zoom: Int, val pointsInside: List<Coordinate>)

    // An area up to 8 tiles wide and 1 tile (in degrees) tall, so that the tile count stays small
    private fun Random.area(): Area {
        val zoom = edgeInt(1..18)
        val tileDegrees = 360.0 / (1 shl zoom)
        val south = edgeDouble(-maxLatitude, maxLatitude - minSize)
        val north = min(maxLatitude, south + edgeDouble(minSize, min(170.0, tileDegrees)))
        val west = edgeDouble(-180.0, 179.999999)
        val width = edgeDouble(minSize, min(359.0, tileDegrees * 8))
        val bounds = CoordinateBounds(north, Coordinate.toLongitude(west + width), south, west)
        val points = List(5) {
            val latitude = edgeDouble(south + inset, north - inset)
            Coordinate(latitude, Coordinate.toLongitude(west + edgeDouble(inset, width - inset)))
        }
        return Area(bounds, zoom, points)
    }

    private fun tileContaining(point: Coordinate, zoom: Int): Tile {
        return TileMath.getTile(point.latitude, point.longitude, zoom)
    }

    private fun Tile.id() = listOf(x, y, z)

    // The 1e-9 allows for rounding
    @Test
    fun `the tile of a location contains it`() {
        forRandom(2000) { coordinate(maxLatitude) to edgeInt(1..20) }.holds { (location, zoom) ->
            val bounds = tileContaining(location, zoom).copy(size = size).getBounds()
            // The easternmost tile ends at 180, which is normalized to -180
            val east = if (bounds.east == -180.0) 180.0 else bounds.east
            val longitude = if (location.longitude == 180.0) east else location.longitude
            location.latitude >= bounds.south - 1e-9 && location.latitude <= bounds.north + 1e-9 &&
                    longitude >= bounds.west - 1e-9 && longitude <= east + 1e-9
        }
    }

    @Test
    fun `the tiles of an area cover every point in it`() {
        forRandom(1000) { area() }.holds { area ->
            val tiles = TileMath.getTiles(area.bounds, area.zoom).map { it.id() }.toSet()
            area.pointsInside.all { tileContaining(it, area.zoom).id() in tiles }
        }
    }

    @Test
    fun `the tiles of an area are not repeated`() {
        forRandom(1000) { area() }.holds { area ->
            val tiles = TileMath.getTiles(area.bounds, area.zoom).map { it.id() }
            tiles.size == tiles.toSet().size
        }
    }
}

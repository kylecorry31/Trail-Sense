package com.kylecorry.trail_sense.shared.map_layers.tiles

import android.util.Size
import com.kylecorry.lynx.anyDouble
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyPair
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.test_utils.anyCoordinate
import kotlin.math.min
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock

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
    private fun anyArea() = anyValue {
        val zoom = anyInt(1, 18).value
        val tileDegrees = 360.0 / (1 shl zoom)
        val south = anyDouble(-maxLatitude, maxLatitude - minSize).value
        val north = min(maxLatitude, south + anyDouble(minSize, min(170.0, tileDegrees)).value)
        val west = anyDouble(-180.0, 179.999999).value
        val width = anyDouble(minSize, min(359.0, tileDegrees * 8)).value
        val bounds = CoordinateBounds(north, Coordinate.toLongitude(west + width), south, west)
        val points = List(5) {
            val latitude = anyDouble(south + inset, north - inset).value
            Coordinate(latitude, Coordinate.toLongitude(west + anyDouble(inset, width - inset).value))
        }
        Area(bounds, zoom, points)
    }

    private fun tileContaining(point: Coordinate, zoom: Int): Tile {
        return TileMath.getTile(point.latitude, point.longitude, zoom)
    }

    private fun Tile.id() = listOf(x, y, z)

    // The 1e-9 allows for rounding
    @Test
    fun `the tile of a location contains it`() {
        checkThat(anyPair(anyCoordinate(maxLatitude), anyInt(1, 20))).satisfies { location, zoom ->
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
        checkThat(anyArea()).satisfies { area ->
            val tiles = TileMath.getTiles(area.bounds, area.zoom).map { it.id() }.toSet()
            area.pointsInside.all { tileContaining(it, area.zoom).id() in tiles }
        }
    }

    @Test
    fun `the tiles of an area are not repeated`() {
        checkThat(anyArea()).satisfies { area ->
            val tiles = TileMath.getTiles(area.bounds, area.zoom).map { it.id() }
            tiles.size == tiles.toSet().size
        }
    }
}

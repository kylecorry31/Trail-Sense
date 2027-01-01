package com.kylecorry.trail_sense.shared.andromeda_temp.geopoint

import com.kylecorry.lynx.anyBoolean
import com.kylecorry.lynx.anyDouble
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.andromeda_temp.ByteRangeReader
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test

/**
 * Finding nearby tide model points. Generates clusters straddling grid cells and the antimeridian.
 */
class NearbyGeoPointsPropertyTest {

    private val stepsPerDegree = 64L
    private val gridStep = 1.0 / stepsPerDegree
    private val cellDegrees = 5

    private data class Search(val center: Coordinate, val radiusMeters: Double, val points: List<Coordinate>)
    private data class Match(val index: Int, val meters: Float)

    // Exact grid steps prevent rounding when the file is written. Half the searches cross the date line.
    private fun anySearch() = anyValue {
        val latitude = anyInt(-17, 17).value * cellDegrees.toDouble()
        val boundary = if (anyBoolean().value) 180.0 else anyInt(-35, 35).value * cellDegrees.toDouble()
        val center = Coordinate(latitude, boundary - gridStep)
        val acrossBoundary = Coordinate(latitude, Coordinate.toLongitude(boundary + gridStep))
        val cluster = List(15) {
            val lat = latitude + anyInt(-32, 32).value * gridStep
            val lon = boundary + anyInt(-32, 32).value * gridStep
            Coordinate(lat, Coordinate.toLongitude(lon))
        }
        Search(center, anyDouble(3_000.0, 50_000.0).value, cluster + acrossBoundary)
    }

    private fun Search.fullScan(): List<Match> {
        return points.mapIndexed { index, point -> Match(index, center.distanceTo(point)) }
            .filter { it.meters <= radiusMeters }
    }

    // Store the original index so two points at the same distance remain distinguishable.
    private suspend fun Search.indexedSearch(): List<Match> {
        val builder = GeoPointFileBuilder(cellDegrees, stepsPerDegree, blockPoints = 4)
        points.forEachIndexed { index, point -> builder.add(point.latitude, point.longitude, index.toLong()) }
        val file = GeoPointFile.open(ByteRangeReader.fromBytes(builder.build()))!!

        return file.getNearbyPoints(center, radiusMeters).map { point ->
            Match(point.getValue("value")!!.toInt(), point.distanceMeters)
        }
    }

    @Test
    fun `nearby points match a full scan and are returned closest first`() {
        checkThat(anySearch()).satisfies { search ->
            val expected = search.fullScan()
            val actual = runBlocking { search.indexedSearch() }

            // Equal distances may be returned in either order.
            val sameMatches = actual.sortedBy { it.index } == expected
            val closestFirst = actual.zipWithNext().all { (a, b) -> a.meters <= b.meters }
            sameMatches && closestFirst
        }
    }
}

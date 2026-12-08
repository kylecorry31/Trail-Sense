package com.kylecorry.trail_sense.shared.andromeda_temp.geopoint

import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.andromeda_temp.ByteRangeReader
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class NearbyGeoPointsTest {

    @Test
    fun findsThePointsWithinTheRadiusClosestFirst() = runBlocking {
        val file = open(
            GeoPointFileBuilder()
                .add(10.05, 20.0, 1)
                .add(10.01, 20.0, 2)
                .add(10.5, 20.0, 3)
        )

        val points = file.getNearbyPoints(Coordinate(10.0, 20.0), 10_000.0)

        assertEquals(listOf(2f, 1f), points.map { it.getValue("value") })
    }

    @Test
    fun findsPointsAcrossTheAntimeridian() = runBlocking {
        val file = open(GeoPointFileBuilder().add(0.0, -179.99, 1))

        val points = file.getNearbyPoints(Coordinate(0.0, 179.99), 10_000.0)

        assertEquals(listOf(1f), points.map { it.getValue("value") })
    }

    private suspend fun open(builder: GeoPointFileBuilder): GeoPointFile {
        return GeoPointFile.open(ByteRangeReader.fromBytes(builder.build()))!!
    }
}

package com.kylecorry.trail_sense.shared.andromeda_temp.geopoint

import com.kylecorry.trail_sense.shared.andromeda_temp.ByteRangeReader
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

class GeoPointFileTest {

    private fun open(builder: GeoPointFileBuilder): GeoPointFile = runBlocking {
        GeoPointFile.open(ByteRangeReader.fromBytes(builder.build()))!!
    }

    private fun countingReader(bytes: ByteArray, onRead: () -> Unit): ByteRangeReader {
        val reader = ByteRangeReader.fromBytes(bytes)
        return ByteRangeReader { offset, length ->
            onRead()
            reader.read(offset, length)
        }
    }

    @Test
    fun `reads the position and values of a point`() = runBlocking {
        val file = open(
            GeoPointFileBuilder(
                fields = listOf(
                    GeoPointFileBuilder.Field("a", 1),
                    GeoPointFileBuilder.Field("b", 2, step = 16.0, offset = -100.0)
                )
            ).add(44.2706, -71.3033, 20, 7)
        )

        val cell = file.getCells(44.0, 45.0, -72.0, -71.0).single()

        assertEquals(1, cell.size)
        assertEquals(44.2706, cell.latitudes[0], 1e-9)
        assertEquals(-71.3033, cell.longitudes[0], 1e-9)
        assertArrayEquals(floatArrayOf(20f), cell.getValues("a"))
        assertArrayEquals(floatArrayOf(12f), cell.getValues("b"))
        assertNull(cell.getValues("c"))
        assertTrue(file.hasField("b"))
        assertFalse(file.hasField("c"))
    }

    @Test
    fun `supports other precisions and field sizes`() = runBlocking {
        val file = open(
            GeoPointFileBuilder(
                cellDegrees = 15,
                stepsPerDegree = 10_000_000,
                fields = listOf(GeoPointFileBuilder.Field("value", 3, step = 0.5))
            ).add(-33.9249123, 18.4241456, 1_000_000)
        )

        val cell = file.getCells(-34.0, -33.0, 18.0, 19.0).single()

        assertEquals(-33.9249123, cell.latitudes[0], 1e-9)
        assertEquals(18.4241456, cell.longitudes[0], 1e-9)
        assertArrayEquals(floatArrayOf(500_000f), cell.getValues("value"))
    }

    @Test
    fun `reads version one files`() = runBlocking {
        val file = open(
            GeoPointFileBuilder(
                version = 1,
                stepsPerDegree = 1000,
                fields = listOf(GeoPointFileBuilder.Field("b", 2, step = 16.0, offset = -100.0))
            ).add(44.27, -71.303, 7).add(44.1, -71.2, 300)
        )

        val cell = file.getCells(44.0, 45.0, -72.0, -71.0).single()

        assertEquals(listOf(44.1, 44.27), cell.latitudes.toList())
        assertEquals(listOf(-71.2, -71.303), cell.longitudes.toList())
        assertEquals(listOf(4700f, 12f), cell.getValues("b")!!.toList())
    }

    @Test
    fun `reads delta fields`() = runBlocking {
        val builder = GeoPointFileBuilder(
            fields = listOf(
                GeoPointFileBuilder.Field("small", 1, delta = true),
                GeoPointFileBuilder.Field("large", 2, step = 0.5, delta = true)
            )
        )
        // Across two cells of one block, with differences that wrap around
        val points = listOf(
            Triple(44.1, -71.2, longArrayOf(250, 65_000)),
            Triple(44.5, -71.4, longArrayOf(3, 10)),
            Triple(44.9, -71.0, longArrayOf(255, 0)),
            Triple(44.2, -66.0, longArrayOf(0, 65_535))
        )
        points.forEach { (latitude, longitude, values) -> builder.add(latitude, longitude, *values) }
        val file = open(builder)

        val cells = file.getCells(44.0, 45.0, -72.0, -61.0)

        assertEquals(listOf(250f, 3f, 255f), cells[0].getValues("small")!!.toList())
        assertEquals(listOf(32_500f, 5f, 0f), cells[0].getValues("large")!!.toList())
        assertEquals(listOf(0f), cells[1].getValues("small")!!.toList())
        assertEquals(32_767.5f, cells[1].getValue("large", 0))
    }

    @Test
    fun `reads pixel centers exactly`() = runBlocking {
        val file = open(GeoPointFileBuilder(stepsPerDegree = 240, centered = true).add(44.5 / 240 + 44, -71.5 / 240 - 71))

        val cell = file.getCells(44.0, 45.0, -72.0, -71.0).single()

        assertEquals((44 * 240 + 44 + 0.5) / 240, cell.latitudes.single())
        assertEquals(-(71 * 240 + 71 + 0.5) / 240, cell.longitudes.single())
    }

    @Test
    fun `supports files without fields`() = runBlocking {
        val file = open(GeoPointFileBuilder(fields = emptyList()).add(10.0, 10.0))

        assertEquals(1, file.getCells(9.0, 11.0, 9.0, 11.0).single().size)
    }

    @Test
    fun `sorts the points of a cell by latitude`() = runBlocking {
        val file = open(GeoPointFileBuilder().add(44.9, -71.0, 3).add(44.1, -71.2, 1).add(44.5, -71.4, 2))

        val cell = file.getCells(44.0, 45.0, -72.0, -71.0).single()

        assertEquals(listOf(1f, 2f, 3f), cell.getValues("value")!!.toList())
        assertEquals(1, cell.firstIndexAtOrAbove(44.3))
        assertEquals(0, cell.firstIndexAtOrAbove(40.0))
        assertEquals(3, cell.firstIndexAtOrAbove(46.0))
    }

    @Test
    fun `returns only the cells with points in the area`() = runBlocking {
        val file = open(GeoPointFileBuilder().add(44.0, -71.0).add(46.0, -71.0).add(10.0, 10.0))

        // 45 degrees is the edge between the first two points' cells
        assertEquals(2, file.getCells(44.0, 46.0, -72.0, -70.0).size)
        assertEquals(1, file.getCells(44.0, 44.5, -72.0, -70.0).size)
        assertEquals(0, file.getCells(0.0, 1.0, 0.0, 1.0).size)
        assertEquals(0, file.getCells(-89.0, -88.0, -179.0, -178.0).size)
    }

    @Test
    fun `wraps around the antimeridian`() = runBlocking {
        val file = open(GeoPointFileBuilder().add(10.0, 179.0).add(10.0, -179.0))

        assertEquals(2, file.getCells(9.0, 11.0, 178.0, 182.0).size)
        assertEquals(2, file.getCells(9.0, 11.0, -182.0, -178.0).size)
        assertEquals(1, file.getCells(9.0, 11.0, 178.0, 179.5).size)
    }

    @Test
    fun `reads the cells of a block with one read and keeps them`() = runBlocking {
        val bytes = GeoPointFileBuilder().add(44.0, -71.0).add(44.0, -66.0).add(44.0, -61.0).add(10.0, 10.0).build()
        var reads = 0
        val file = GeoPointFile.open(countingReader(bytes) { reads++ })!!
        val readByOpening = reads

        assertEquals(3, file.getCells(44.0, 44.5, -72.0, -60.0).size)
        assertEquals(1, reads - readByOpening)
        file.getCells(10.0, 10.5, 10.0, 10.5)
        file.getCells(44.0, 44.5, -72.0, -60.0)
        assertEquals(1, reads - readByOpening)
    }

    @Test
    fun `reads a block again after the cache is cleared`() = runBlocking {
        val bytes = GeoPointFileBuilder().add(44.0, -71.0).build()
        var reads = 0
        val file = GeoPointFile.open(countingReader(bytes) { reads++ })!!
        val readByOpening = reads

        file.getCells(44.0, 44.5, -72.0, -70.0)
        file.clearCache()
        assertEquals(1, file.getCells(44.0, 44.5, -72.0, -70.0).size)
        assertEquals(2, reads - readByOpening)
    }

    @Test
    fun `reads only the blocks that are needed`() = runBlocking {
        val bytes = GeoPointFileBuilder(blockPoints = 1).add(44.0, -71.0).add(44.0, -66.0).add(10.0, 10.0).build()
        var reads = 0
        val file = GeoPointFile.open(countingReader(bytes) { reads++ })!!
        val readByOpening = reads

        assertEquals(1, file.getCells(44.0, 44.5, -72.0, -70.5).size)
        assertEquals(1, reads - readByOpening)
        assertEquals(2, file.getCells(44.0, 44.5, -72.0, -65.0).size)
        assertEquals(2, reads - readByOpening)
    }

    @Test
    fun `reads the properties stored in the file header`() = runBlocking {
        val file = open(GeoPointFileBuilder(properties = mapOf("type" to "peaks", "radius_meters" to 4000)))

        assertEquals("peaks", file.getStringProperty("type"))
        assertEquals(4000.0, file.getNumberProperty("radius_meters"))
        assertNull(file.getNumberProperty("type"))
        assertNull(file.getStringProperty("missing"))
    }

    @Test
    fun `reads a file written by the generator`() = runBlocking {
        assertGeneratorSample("generator_sample.tsgeo")
    }

    @Test
    fun `reads a version one file written by the generator`() = runBlocking {
        assertGeneratorSample("generator_sample_v1.tsgeo")
    }

    // Written by generate-geo-point-test-data.py in the earth model generator (version 1 by an older one)
    private suspend fun assertGeneratorSample(name: String) {
        val bytes = javaClass.getResourceAsStream("/geo_points/$name")!!.use { it.readBytes() }
        val file = GeoPointFile.open(ByteRangeReader.fromBytes(bytes))!!

        assertEquals("test", file.getStringProperty("type"))
        assertEquals(1234.5, file.getNumberProperty("radius_meters"))

        val washington = file.getCells(44.0, 44.5, -72.0, -71.0).single()
        assertEquals(listOf(44.27, 44.270583), washington.latitudes.toList())
        assertEquals(listOf(-71.3, -71.303333), washington.longitudes.toList())
        assertEquals(listOf(4f, 3f), washington.getValues("kind")!!.toList())
        assertEquals(listOf(1000f, 1916.5f), washington.getValues("height")!!.toList())

        val capeTown = file.getCells(-34.0, -33.0, 18.0, 19.0).single()
        assertEquals(-33.9249, capeTown.latitudes.single(), 1e-9)
        assertEquals(18.4241, capeTown.longitudes.single(), 1e-9)
        assertEquals(12f, capeTown.getValues("height")!!.single())

        val antimeridian = file.getCells(9.0, 11.0, 179.0, 180.0).single()
        assertEquals(179.999999, antimeridian.longitudes.single(), 1e-9)
        assertEquals(-100f, antimeridian.getValues("height")!!.single())

        val southPole = file.getCells(-90.0, -89.0, -180.0, -179.0).single()
        assertEquals(-90.0, southPole.latitudes.single(), 1e-9)
        assertEquals(-180.0, southPole.longitudes.single(), 1e-9)
    }

    @Test
    fun `ignores files it does not understand`() = runBlocking {
        suspend fun open(bytes: ByteArray) = GeoPointFile.open(ByteRangeReader.fromBytes(bytes))

        val valid = GeoPointFileBuilder().add(1.0, 1.0).build()
        assertNotNull(open(valid))
        assertNotNull(open(GeoPointFileBuilder().build()))
        assertNull(open(ByteArray(0)))
        assertNull(open(GeoPointFileBuilder(magic = "NOPE").add(1.0, 1.0).build()))
        assertNull(open(GeoPointFileBuilder(version = 3).add(1.0, 1.0).build()))
        assertNull(open(GeoPointFileBuilder(cellDegrees = 7).build()))
        assertNull(open(GeoPointFileBuilder(fields = listOf(GeoPointFileBuilder.Field("value", 5))).build()))
        // Cut off in the directory, which follows the header and metadata
        val metadataBytes = ByteBuffer.wrap(valid, 8, 4).order(ByteOrder.LITTLE_ENDIAN).int
        assertNull(open(valid.copyOf(16 + metadataBytes + 6)))
    }

    @Test
    fun `tries a block again if it failed to read`() = runBlocking {
        val bytes = GeoPointFileBuilder().add(44.0, -71.0).build()
        var failing = false
        val file = GeoPointFile.open(ByteRangeReader { offset, length ->
            if (failing) throw IOException()
            ByteRangeReader.fromBytes(bytes).read(offset, length)
        })!!

        failing = true
        assertEquals(0, file.getCells(44.0, 45.0, -72.0, -71.0).size)
        failing = false
        assertEquals(1, file.getCells(44.0, 45.0, -72.0, -71.0).size)
    }

    @Test
    fun `has no points where the file cannot be read`() = runBlocking {
        val bytes = GeoPointFileBuilder(blockPoints = 1).add(10.0, 10.0).add(44.0, -71.0).build()
        val file = GeoPointFile.open(ByteRangeReader.fromBytes(bytes.copyOf(bytes.size - 1)))!!

        // The blocks are in order from the south, so the last block of the file has the cell at 44 degrees
        assertEquals(1, file.getCells(10.0, 11.0, 10.0, 11.0).size)
        assertEquals(0, file.getCells(44.0, 45.0, -72.0, -71.0).size)
    }

    @Test
    fun `has no points where a block is corrupt`() = runBlocking {
        val bytes = GeoPointFileBuilder().add(44.0, -71.0).build()
        bytes[bytes.size - 3] = (bytes[bytes.size - 3].toInt() xor 0xFF).toByte()
        val file = GeoPointFile.open(ByteRangeReader.fromBytes(bytes))!!

        // Either the block does not inflate or it does not decode, but it does not throw
        assertTrue(file.getCells(44.0, 45.0, -72.0, -71.0).size <= 1)
    }
}

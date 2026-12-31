package com.kylecorry.trail_sense.shared.andromeda_temp.geopoint

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseDouble
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.edgeCaseLong
import com.kylecorry.lynx.everySample
import com.kylecorry.sol.math.arithmetic.Arithmetic
import com.kylecorry.trail_sense.shared.andromeda_temp.ByteRangeReader
import com.kylecorry.trail_sense.test_utils.Approximately
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test

/**
 * The binary geopoint format used for bundled map points.
 * Generated: files with various grid sizes, precisions, value sizes, block sizes and encodings,
 * holding 0 to 30 points anywhere on Earth. Each file is written, then read back.
 */
class GeoPointFilePropertyTest {

    private data class Point(val latitude: Double, val longitude: Double, val value: Float)

    // A rectangle to read, in degrees. West may be greater than 180 or less than -180.
    private data class Area(val south: Double, val north: Double, val west: Double, val east: Double) {
        operator fun contains(point: Point): Boolean {
            // An area can extend past the antimeridian, so also try the point one turn either way
            val longitudes = listOf(-360.0, 0.0, 360.0).map { point.longitude + it }
            return point.latitude in south..north && longitudes.any { it in west..east }
        }
    }

    /**
     * The settings and points of one file.
     * bytes: size of each value, delta: values stored as differences, blockPoints: points per compressed block,
     * stepsPerDegree: position precision, centered: whether positions are in the middle of a step.
     */
    private data class FileSpec(
        val cellDegrees: Int,
        val stepsPerDegree: Long,
        val centered: Boolean,
        val bytes: Int,
        val delta: Boolean,
        val blockPoints: Int,
        val points: List<Point>
    ) {
        fun build(): ByteArray {
            val field = GeoPointFileBuilder.Field(FIELD, bytes, delta = delta)
            val builder = GeoPointFileBuilder(cellDegrees, stepsPerDegree, centered, listOf(field), blockPoints)
            points.forEach { builder.add(it.latitude, it.longitude, it.value.toLong()) }
            return builder.build()
        }
    }

    // Reading this returns every point in a file
    private val wholeWorld = Area(-90.0, 90.0, -180.0, 179.999999999)

    // A random file. Values use the full range of their size.
    private fun Random.fileSpec(): FileSpec {
        // Three bytes is the largest size a float can hold exactly
        val bytes = edgeCaseInt(1..3)
        return FileSpec(
            cellDegrees = listOf(5, 15, 30, 90).random(this),
            stepsPerDegree = listOf(1L, 240L, 10_000L, 10_000_000L).random(this),
            centered = nextBoolean(),
            bytes = bytes,
            delta = nextBoolean(),
            blockPoints = edgeCaseInt(1..50),
            points = List(edgeCaseInt(0..30)) {
                val value = edgeCaseLong(0L until (1L shl (8 * bytes))).toFloat()
                Point(edgeCaseDouble(-90.0, 90.0), edgeCaseDouble(-180.0, 180.0), value)
            }
        )
    }

    // A random area, which may cross the antimeridian
    private fun Random.area(): Area {
        val south = edgeCaseDouble(-90.0, 90.0)
        val west = edgeCaseDouble(-360.0, 360.0)
        return Area(south, edgeCaseDouble(south, 90.0), west, west + edgeCaseDouble(0.0, 360.0))
    }

    private fun FileSpec.open(): GeoPointFile = runBlocking {
        GeoPointFile.open(ByteRangeReader.fromBytes(build()))!!
    }

    private fun GeoPointFile.read(area: Area): List<Point> = runBlocking {
        getCells(area.south, area.north, area.west, area.east).flatMap { cell ->
            List(cell.size) { Point(cell.latitudes[it], cell.longitudes[it], cell.getValue(FIELD, it)!!) }
        }
    }

    @Test
    fun `every value written is read back`() {
        checkThat(everySample { fileSpec() }).satisfies { spec ->
            val read = spec.open().read(wholeWorld)
            read.map { it.value }.sorted() == spec.points.map { it.value }.sorted()
        }
    }

    // Positions are rounded when written, so they are not exact
    @Test
    fun `every position is read back to the precision of the file`() {
        checkThat(everySample { fileSpec() }).satisfies { spec ->
            val read = spec.open().read(wholeWorld)
            // WHY: The north pole is stored as the step below it, so allow slightly over one step
            val tolerance = 1.001 / spec.stepsPerDegree
            spec.points.all { written ->
                read.any {
                    Arithmetic.isCloseTo(it.latitude, written.latitude, tolerance) &&
                            Approximately.equalLongitudes(it.longitude, written.longitude, tolerance)
                }
            }
        }
    }

    // It may return more, because whole grid cells are read
    @Test
    fun `reading an area returns every point inside it`() {
        checkThat(everySample { fileSpec() to area() }).satisfies { (spec, area) ->
            val file = spec.open()
            val expected = file.read(wholeWorld).filter { it in area }
            val actual = file.read(area).toSet()
            actual.containsAll(expected)
        }
    }

    // A valid file with up to 8 bytes overwritten, and sometimes cut short
    private fun Random.corruptedFile(): ByteArray {
        val bytes = fileSpec().build()
        repeat(edgeCaseInt(1..8)) {
            bytes[edgeCaseInt(bytes.indices)] = nextInt().toByte()
        }
        return if (nextInt(4) == 0) bytes.copyOf(edgeCaseInt(0..bytes.size)) else bytes
    }

    // The check is that no exception escapes
    @Test
    fun `reading a corrupted file never throws`() {
        checkThat(everySample { corruptedFile() }).satisfies { bytes ->
            runBlocking {
                val file = GeoPointFile.open(ByteRangeReader.fromBytes(bytes))
                file?.getCells(-90.0, 90.0, -180.0, 180.0)
            }
            true
        }
    }

    // Random bytes in place of a compressed block
    private fun Random.randomBlock(): ByteArray {
        // WHY: Small numbers are more likely to get past the first checks
        return ByteArray(edgeCaseInt(0..40)) {
            (if (nextBoolean()) edgeCaseInt(0..3) else edgeCaseInt(0..255)).toByte()
        }
    }

    // These are the two exceptions which callers handle
    @Test
    fun `an invalid block is rejected with a documented exception`() {
        val field = GeoPointField(FIELD, 2, 1.0, 0.0, delta = true)
        val decoder = GeoPointBlockDecoder(GeoPointGrid(30, 4), listOf(field))
        checkThat(everySample { randomBlock() }).satisfies { block ->
            val error = runCatching { decoder.decode(block, 0, 71) }.exceptionOrNull()
            error == null || error is IllegalArgumentException || error is IndexOutOfBoundsException
        }
    }

    private companion object {
        const val FIELD = "value"
    }
}

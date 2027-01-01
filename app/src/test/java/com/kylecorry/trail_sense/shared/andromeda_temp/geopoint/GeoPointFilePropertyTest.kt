package com.kylecorry.trail_sense.shared.andromeda_temp.geopoint

import com.kylecorry.lynx.anyBoolean
import com.kylecorry.lynx.anyByte
import com.kylecorry.lynx.anyDouble
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyLong
import com.kylecorry.lynx.anyOf
import com.kylecorry.lynx.anyPair
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.anyWeighted
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.trail_sense.shared.andromeda_temp.ByteRangeReader
import com.kylecorry.trail_sense.test_utils.Approximately
import kotlin.math.abs
import kotlin.math.round
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test

/**
 * The binary geopoint format used for bundled map points.
 * Generated: files with various grid sizes, precisions, value sizes, block sizes and encodings,
 * holding 0 to 30 points anywhere on Earth. Each file is written, then read back.
 */
class GeoPointFilePropertyTest {

    private data class Point(val id: Int, val latitude: Double, val longitude: Double, val value: Float)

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
            // Cells reorder records, and two points can have the same value and position.
            val fields = listOf(field, GeoPointFileBuilder.Field("id", 1))
            val builder = GeoPointFileBuilder(cellDegrees, stepsPerDegree, centered, fields, blockPoints)
            points.forEach { builder.add(it.latitude, it.longitude, it.value.toLong(), it.id.toLong()) }
            return builder.build()
        }
    }

    // Reading this returns every point in a file
    private val wholeWorld = Area(-90.0, 90.0, -180.0, 179.999999999)

    // A random file. Values use the full range of their size.
    private fun anyFileSpec() = anyValue {
        // Three bytes is the largest size a float can hold exactly
        val bytes = anyInt(1, 3).value
        FileSpec(
            cellDegrees = anyOf(5, 15, 30, 90).value,
            stepsPerDegree = anyOf(1L, 240L, 10_000L, 10_000_000L).value,
            centered = anyBoolean().value,
            bytes = bytes,
            delta = anyBoolean().value,
            blockPoints = anyInt(1, 50).value,
            points = List(anyInt(0, 30).value) { id ->
                val value = anyLong(0L, (1L shl (8 * bytes)) - 1).value.toFloat()
                Point(id, anyDouble(-90.0, 90.0).value, anyDouble(-180.0, 180.0).value, value)
            }
        )
    }

    // A random area, which may cross the antimeridian
    private fun anyArea() = anyValue {
        val south = anyDouble(-90.0, 90.0).value
        val west = anyDouble(-360.0, 360.0).value
        Area(south, anyDouble(south, 90.0).value, west, west + anyDouble(0.0, 360.0).value)
    }

    private fun FileSpec.open(): GeoPointFile = runBlocking {
        GeoPointFile.open(ByteRangeReader.fromBytes(build()))!!
    }

    private fun GeoPointFile.read(area: Area): List<Point> = runBlocking {
        getCells(area.south, area.north, area.west, area.east).flatMap { cell ->
            List(cell.size) { i ->
                Point(
                    cell.getValue("id", i)!!.toInt(),
                    cell.latitudes[i],
                    cell.longitudes[i],
                    cell.getValue(FIELD, i)!!
                )
            }
        }
    }

    // Grid lines are whole steps from zero, and cell centers are half steps from them.
    // At the finest precision, converting degrees back to steps can lose a few decimal places.
    private fun FileSpec.onGrid(degrees: Double): Boolean {
        val steps = degrees * stepsPerDegree
        val distanceToGridLine = abs(steps - round(steps))
        val offset = if (centered) 0.5 else 0.0
        return abs(distanceToGridLine - offset) < 0.000001
    }

    // The nearest grid position is at most half a step away, except at the excluded north edge.
    private fun FileSpec.matches(original: Point, stored: Point): Boolean {
        val step = 1.0 / stepsPerDegree
        val halfStep = step / 2 + 1e-12
        val latitudeTolerance = if (!centered && original.latitude > 90 - halfStep) step + 1e-12 else halfStep
        return original.id == stored.id && original.value == stored.value &&
            onGrid(stored.latitude) && onGrid(stored.longitude) &&
            abs(original.latitude - stored.latitude) <= latitudeTolerance &&
            Approximately.equalLongitudes(original.longitude, stored.longitude, halfStep)
    }

    @Test
    fun `every value is read back at a nearest grid position`() {
        checkThat(anyFileSpec()).satisfies { spec ->
            val stored = spec.open().read(wholeWorld).sortedBy { it.id }
            stored.size == spec.points.size && stored.indices.all { spec.matches(spec.points[it], stored[it]) }
        }
    }

    // It may return more, because whole grid cells are read
    @Test
    fun `reading an area returns every point inside it`() {
        checkThat(anyPair(anyFileSpec(), anyArea())).satisfies { spec, area ->
            val file = spec.open()
            val expected = file.read(wholeWorld).filter { it in area }
            val actual = file.read(area).toSet()
            actual.containsAll(expected)
        }
    }

    // A valid file with up to 8 bytes overwritten, and sometimes cut short
    private fun anyCorruptedFile() = anyValue {
        val bytes = anyFileSpec().value.build()
        repeat(anyInt(1, 8).value) {
            bytes[anyInt(0, bytes.lastIndex).value] = anyByte().value
        }
        val truncate = anyWeighted(1 to anyOf(true), 3 to anyOf(false)).value
        if (truncate) bytes.copyOf(anyInt(0, bytes.size).value) else bytes
    }

    // The check is that no exception escapes
    @Test
    fun `reading a corrupted file never throws`() {
        checkThat(anyCorruptedFile()).satisfies { bytes ->
            runBlocking {
                val file = GeoPointFile.open(ByteRangeReader.fromBytes(bytes))
                file?.getCells(-90.0, 90.0, -180.0, 180.0)
            }
            true
        }
    }

    // Random bytes in place of a compressed block
    private fun anyCompressedBlock() = anyValue {
        // WHY: Small numbers are more likely to get past the first checks
        ByteArray(anyInt(0, 40).value) {
            (if (anyBoolean().value) anyInt(0, 3).value else anyInt(0, 255).value).toByte()
        }
    }

    // These are the two exceptions which callers handle
    @Test
    fun `an invalid block is rejected with a documented exception`() {
        val field = GeoPointField(FIELD, 2, 1.0, 0.0, delta = true)
        val decoder = GeoPointBlockDecoder(GeoPointGrid(30, 4), listOf(field))
        checkThat(anyCompressedBlock()).satisfies { block ->
            val error = runCatching { decoder.decode(block, 0, 71) }.exceptionOrNull()
            error == null || error is IllegalArgumentException || error is IndexOutOfBoundsException
        }
    }

    private companion object {
        const val FIELD = "value"
    }
}

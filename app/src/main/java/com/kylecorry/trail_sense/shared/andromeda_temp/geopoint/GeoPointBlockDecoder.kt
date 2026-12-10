package com.kylecorry.trail_sense.shared.andromeda_temp.geopoint

import com.kylecorry.luna.struct.BytePlanes
import com.kylecorry.luna.struct.VarintReader

class GeoPointBlockDecoder(private val grid: GeoPointGrid, private val fields: List<GeoPointField>) {

    /**
     * The cells of a block that holds cells [firstCell] to [lastCell], throwing an [IllegalArgumentException] (or an
     * [IndexOutOfBoundsException]) if it is not valid.
     */
    fun decode(data: ByteArray, firstCell: Int, lastCell: Int): Map<Int, GeoPointCell> {
        val reader = VarintReader(data)
        val cellIds = readCellIds(reader, firstCell, lastCell)
        val counts = IntArray(cellIds.size) { reader.nextInt() }
        val total = counts.fold(0L) { sum, count -> sum + count }
        val fieldBytes = fields.sumOf { it.bytes }
        // WHY: Every point takes at least one byte for its position, even if the file has no fields
        require(total * (fieldBytes + 1) <= data.size - reader.offset) { "The block has more points than bytes" }
        val positions = Array(cellIds.size) { readPositions(reader, counts[it]) }
        val storedFields = readFields(data, reader.offset, total.toInt())

        val cells = HashMap<Int, GeoPointCell>(cellIds.size)
        var firstPoint = 0
        for (i in cellIds.indices) {
            val cell = cellIds[i]
            // WHY: Points are stored in Morton order, so they must be re-sorted by latitude, then longitude
            val sortedIndices = positions[i].indices.sortedBy { positions[i][it] }
            val cellPositions = LongArray(counts[i]) { positions[i][sortedIndices[it]] }
            val stored = fields.mapIndexed { index, field ->
                toBytes(storedFields[index], field.bytes, counts[i]) { firstPoint + sortedIndices[it] }
            }
            cells[cell] = GeoPointCell(
                DoubleArray(counts[i]) { grid.getLatitude(cell, cellPositions[it]) },
                DoubleArray(counts[i]) { grid.getLongitude(cell, cellPositions[it]) },
                fields,
                stored
            )
            firstPoint += counts[i]
        }
        return cells
    }

    // WHY: The file stores each cell as the gap after the one before it
    private fun readCellIds(reader: VarintReader, firstCell: Int, lastCell: Int): IntArray {
        val count = reader.nextInt()
        require(count <= lastCell - firstCell + 1) { "The block has more cells than its range" }
        var cell = firstCell - 1
        return IntArray(count) {
            cell += reader.nextInt() + 1
            require(cell <= lastCell) { "A cell is outside of the block" }
            cell
        }
    }

    // WHY: The file stores each point as the difference from the one before it in its cell, in Morton order
    private fun readPositions(reader: VarintReader, count: Int): LongArray {
        var code = 0L
        return LongArray(count) {
            code += reader.nextLong()
            grid.getPosition(code)
        }
    }

    private fun readFields(data: ByteArray, offset: Int, count: Int): List<LongArray> {
        var planeStart = offset
        return fields.map { field ->
            val stored = BytePlanes.readUnsigned(data, planeStart, count, field.bytes)
            planeStart += field.bytes * count
            if (field.delta) {
                undoDelta(stored, field.bytes)
            }
            stored
        }
    }

    private fun undoDelta(stored: LongArray, bytes: Int) {
        val mask = (1L shl (8 * bytes)) - 1
        for (i in 1 until stored.size) {
            stored[i] = (stored[i - 1] + stored[i]) and mask
        }
    }

    private inline fun toBytes(stored: LongArray, bytes: Int, count: Int, getIndex: (Int) -> Int): ByteArray {
        val output = ByteArray(count * bytes)
        for (i in 0 until count) {
            val value = stored[getIndex(i)]
            for (b in 0 until bytes) {
                output[i * bytes + b] = (value shr (8 * b)).toByte()
            }
        }
        return output
    }
}

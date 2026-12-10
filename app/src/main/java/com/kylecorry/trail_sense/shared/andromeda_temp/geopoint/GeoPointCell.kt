package com.kylecorry.trail_sense.shared.andromeda_temp.geopoint

import com.kylecorry.trail_sense.shared.andromeda_temp.BinarySearch

/**
 * @param stored the stored values of each field, in the order of [fields], with [GeoPointField.bytes] little endian
 * bytes per point
 */
class GeoPointCell(
    val latitudes: DoubleArray,
    val longitudes: DoubleArray,
    private val fields: List<GeoPointField>,
    private val stored: List<ByteArray>
) {
    val size get() = latitudes.size

    /**
     * The values of a field for every point, or null if the file has no such field.
     */
    fun getValues(field: String): FloatArray? {
        val index = getFieldIndex(field)
        if (index < 0) {
            return null
        }
        return FloatArray(size) { fields[index].decode(stored[index], it) }
    }

    /**
     * The value of a field for a point, or null if the file has no such field.
     */
    fun getValue(field: String, point: Int): Float? {
        val index = getFieldIndex(field)
        if (index < 0) {
            return null
        }
        return fields[index].decode(stored[index], point)
    }

    /**
     * The index of the first point at or north of a latitude (the size if there is none).
     */
    fun firstIndexAtOrAbove(latitude: Double): Int {
        return BinarySearch.firstIndexAtOrAbove(latitudes, latitude)
    }

    private fun getFieldIndex(field: String): Int {
        return fields.indexOfFirst { it.name == field }
    }
}

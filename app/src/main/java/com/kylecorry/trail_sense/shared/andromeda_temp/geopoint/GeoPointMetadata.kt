package com.kylecorry.trail_sense.shared.andromeda_temp.geopoint

import androidx.annotation.Keep
import com.kylecorry.andromeda.json.JsonConvert
import com.kylecorry.sol.math.arithmetic.Arithmetic

/**
 * A value that every point of a [GeoPointFile] has, stored as an unsigned integer of [bytes] bytes. A [delta] field is
 * stored in the file as the difference from the point before it in its block.
 */
class GeoPointField(
    val name: String,
    val bytes: Int,
    private val step: Double,
    private val offset: Double,
    val delta: Boolean = false
) {
    fun decode(stored: Long): Float {
        return (stored * step + offset).toFloat()
    }

    /**
     * Decodes the value at [index] of [stored], which holds [bytes] little endian bytes per value.
     */
    fun decode(stored: ByteArray, index: Int): Float {
        var value = 0L
        for (b in 0 until bytes) {
            value = value or ((stored[index * bytes + b].toLong() and 0xFF) shl (8 * b))
        }
        return decode(value)
    }
}

class GeoPointMetadata(
    val grid: GeoPointGrid,
    val fields: List<GeoPointField>,
    val properties: Map<String, Any?>
) {
    companion object {
        /**
         * Parses the metadata of a file of [version] 1 or 2, throwing an [IllegalArgumentException] if it is not valid.
         */
        fun parse(json: String, version: Int): GeoPointMetadata {
            val metadata = requireNotNull(JsonConvert.fromJson<GeoPointMetadataJson>(json)) { "Invalid metadata" }
            val fields = metadata.fields.orEmpty().map {
                val bytes = requireNotNull(it.bytes) { "A field has no size" }
                require(bytes in 1..4) { "Fields must be 1 to 4 bytes" }
                GeoPointField(
                    requireNotNull(it.name) { "A field has no name" },
                    bytes,
                    it.step ?: 1.0,
                    it.offset ?: 0.0,
                    version >= 2 && it.delta == true
                )
            }
            val cellDegrees = requireNotNull(metadata.cell_degrees) { "No cell size" }
            val grid = if (version >= 2) {
                val stepsPerDegree = requireNotNull(metadata.steps_per_degree) { "No steps per degree" }
                GeoPointGrid(cellDegrees, stepsPerDegree, metadata.centered == true)
            } else {
                val decimals = requireNotNull(metadata.decimals) { "No decimals" }
                require(decimals in 0..MAX_DECIMALS) { "Too many decimals" }
                GeoPointGrid(cellDegrees, Arithmetic.power(10, decimals))
            }
            return GeoPointMetadata(grid, fields, metadata.properties.orEmpty())
        }

        private const val MAX_DECIMALS = 7
    }
}

@Keep
@Suppress("ConstructorParameterNaming")
private class GeoPointMetadataJson(
    val cell_degrees: Int?,
    val decimals: Int?,
    val steps_per_degree: Int?,
    val centered: Boolean?,
    val fields: List<GeoPointFieldJson>?,
    val properties: Map<String, Any?>?
)

@Keep
private class GeoPointFieldJson(
    val name: String?,
    val bytes: Int?,
    val step: Double?,
    val offset: Double?,
    val delta: Boolean?
)

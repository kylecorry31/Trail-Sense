package com.kylecorry.trail_sense.tools.map.infrastructure

import android.graphics.RectF
import com.kylecorry.luna.struct.VarintReader
import java.io.InputStream
import java.util.zip.InflaterInputStream

/**
 * Reads the land shapes file made by land_vectors.py in the Trail Sense Earth Model, which documents the format.
 */
object LandShapesReader {

    private const val STEPS_PER_DEGREE = 100f
    private const val OPAQUE = 0xFF shl 24

    fun read(stream: InputStream): LandShapes {
        val reader = VarintReader(InflaterInputStream(stream).use { it.readBytes() })
        val land = readRingSizes(reader)
        val lakes = readRingSizes(reader)
        val landColor = readColor(reader)
        val coloredAreas = List(reader.nextInt()) { readColor(reader) to readRingSizes(reader) }

        val sections = listOf(land, lakes) + coloredAreas.map { it.second }
        val rings = sections.flatten().flatten()
        readCoordinates(reader, rings, 0)
        readCoordinates(reader, rings, 1)

        return LandShapes(
            toPolygons(land),
            toPolygons(lakes),
            landColor,
            coloredAreas.map { (color, polygons) -> color to toPolygons(polygons) }
        )
    }

    private fun readColor(reader: VarintReader): Int {
        return reader.nextInt() or OPAQUE
    }

    private fun readRingSizes(reader: VarintReader): List<List<FloatArray>> {
        return List(reader.nextInt()) {
            List(reader.nextInt()) { FloatArray(reader.nextInt() * 2) }
        }
    }

    /**
     * @param axis 0 for the longitudes, 1 for the latitudes
     */
    private fun readCoordinates(reader: VarintReader, rings: List<FloatArray>, axis: Int) {
        var value = 0
        for (ring in rings) {
            for (i in axis until ring.size step 2) {
                value += fromZigzag(reader.nextInt())
                ring[i] = value / STEPS_PER_DEGREE
            }
        }
    }

    private fun toPolygons(polygons: List<List<FloatArray>>): List<LandPolygon> {
        return polygons.map { LandPolygon(it, getBounds(it[0])) }
    }

    private fun getBounds(exterior: FloatArray): RectF {
        val bounds = RectF(exterior[0], exterior[1], exterior[0], exterior[1])
        for (i in 2 until exterior.size step 2) {
            bounds.left = minOf(bounds.left, exterior[i])
            bounds.right = maxOf(bounds.right, exterior[i])
            bounds.top = minOf(bounds.top, exterior[i + 1])
            bounds.bottom = maxOf(bounds.bottom, exterior[i + 1])
        }
        return bounds
    }

    private fun fromZigzag(value: Int): Int {
        return (value ushr 1) xor -(value and 1)
    }
}

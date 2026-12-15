package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.trail_maps.mapsforge

import org.mapsforge.core.model.LatLong
import org.mapsforge.map.datastore.Way
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos

object WayJoiner {

    class JoinedLine(val layer: Byte, val points: List<LatLong>)

    private const val MAX_JOIN_TURN_DEGREES = 100.0

    fun join(ways: List<Way>): List<JoinedLine> {
        val segments = ways.map { it.latLongs[0].toList() }
        val used = BooleanArray(segments.size)
        val byEndpoint = HashMap<LatLong, MutableList<Int>>()
        segments.forEachIndexed { index, segment ->
            byEndpoint.getOrPut(segment.first()) { mutableListOf() }.add(index)
            byEndpoint.getOrPut(segment.last()) { mutableListOf() }.add(index)
        }

        val lines = ArrayList<JoinedLine>()
        for (start in segments.indices) {
            if (used[start]) continue
            used[start] = true
            val points = segments[start].toMutableList()
            extend(points, atEnd = true, segments, used, byEndpoint)
            extend(points, atEnd = false, segments, used, byEndpoint)
            lines.add(JoinedLine(ways[start].layer, points))
        }
        return lines
    }

    private fun extend(
        points: MutableList<LatLong>,
        atEnd: Boolean,
        segments: List<List<LatLong>>,
        used: BooleanArray,
        byEndpoint: Map<LatLong, List<Int>>
    ) {
        while (true) {
            val joint = if (atEnd) points.last() else points.first()
            val before = if (atEnd) points[points.size - 2] else points[1]
            val next = (byEndpoint[joint] ?: emptyList())
                .filter { !used[it] }
                .map { index ->
                    val segment = segments[index]
                    val oriented = if (segment.first() == joint) segment else segment.asReversed()
                    index to oriented
                }
                .minByOrNull { (_, oriented) -> turnDegrees(before, joint, oriented[1]) }
                ?: return
            val (index, oriented) = next
            if (turnDegrees(before, joint, oriented[1]) > MAX_JOIN_TURN_DEGREES) {
                return
            }
            used[index] = true
            if (atEnd) {
                points.addAll(oriented.drop(1))
            } else {
                points.addAll(0, oriented.drop(1).asReversed())
            }
        }
    }

    private fun turnDegrees(before: LatLong, joint: LatLong, after: LatLong): Double {
        val scale = cos(Math.toRadians(joint.latitude))
        val inX = (joint.longitude - before.longitude) * scale
        val inY = joint.latitude - before.latitude
        val outX = (after.longitude - joint.longitude) * scale
        val outY = after.latitude - joint.latitude
        val turn = atan2(inX * outY - inY * outX, inX * outX + inY * outY)
        return Math.toDegrees(abs(turn))
    }
}

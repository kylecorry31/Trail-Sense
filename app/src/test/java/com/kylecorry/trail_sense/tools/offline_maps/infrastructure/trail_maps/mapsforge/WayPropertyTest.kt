package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.trail_maps.mapsforge

import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import org.junit.jupiter.api.Test
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Tag
import org.mapsforge.map.datastore.Way

/**
 * Joining and grouping the trail segments ("ways") read from map files.
 * Generated: up to 8 ways on a small grid, so that many of them share points.
 */
class WayPropertyTest {

    // A coarse grid, so that ways often share end points
    private fun anyPoint() = anyValue {
        LatLong(anyInt(0, 3).value * 0.001, anyInt(0, 3).value * 0.001)
    }

    private fun anyWay() = anyValue {
        val points = List(anyInt(2, 5).value) { anyPoint().value }.toTypedArray()
        Way(0, listOf(Tag("highway", "path")), arrayOf(points), null)
    }

    private fun anyWays() = anyList(anyWay(), 1..8)

    // The piece of line between two points, ignoring which direction it is drawn
    private fun segment(a: LatLong, b: LatLong): Set<LatLong> = setOf(a, b)

    private fun segments(points: List<LatLong>) = points.zipWithNext(::segment)

    // How many times each segment occurs
    private fun List<Set<LatLong>>.counts() = groupingBy { it }.eachCount()

    @Test
    fun `joining ways keeps every segment exactly once`() {
        checkThat(anyWays()).satisfies { ways ->
            val original = ways.flatMap { segments(it.latLongs[0].toList()) }
            val joined = WayJoiner.join(ways).flatMap { segments(it.points) }
            joined.counts() == original.counts()
        }
    }

    @Test
    fun `every way is in exactly one cluster`() {
        checkThat(anyWays()).satisfies { ways ->
            val clustered = ConnectedWayClusterFinder.findClusters(ways).flatten()
            clustered.size == ways.size && clustered.toSet() == ways.toSet()
        }
    }
}

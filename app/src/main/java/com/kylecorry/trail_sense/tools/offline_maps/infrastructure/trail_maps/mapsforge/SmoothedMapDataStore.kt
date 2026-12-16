package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.trail_maps.mapsforge

import org.mapsforge.core.model.Tile
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.datastore.MapReadResult
import org.mapsforge.map.datastore.MultiMapDataStore
import org.mapsforge.map.datastore.Way
import org.mapsforge.map.datastore.WayFilter

class SmoothedMapDataStore : MultiMapDataStore(DataPolicy.DEDUPLICATE) {

    override fun readMapData(upperLeft: Tile, lowerRight: Tile, wayFilter: WayFilter): MapReadResult? {
        return super.readMapData(upperLeft, lowerRight, wayFilter)?.also { smooth(it, upperLeft) }
    }

    private fun smooth(result: MapReadResult, tile: Tile) {
        if (tile.zoomLevel < MIN_SMOOTHED_ZOOM) {
            return
        }
        val mapSize = MercatorProjection.getMapSize(tile.zoomLevel, tile.tileSize)
        result.ways.replaceAll { smooth(it, mapSize) }
    }

    private fun smooth(way: Way, mapSize: Long): Way {
        if (!isSmoothable(way)) {
            return way
        }
        val parts = Array(way.latLongs.size) { WaySmoother.smooth(way.latLongs[it], mapSize) }
        return Way(way.layer, way.tags, parts, way.labelPosition, way.sourceTile)
    }

    private fun isSmoothable(way: Way): Boolean {
        return way.tags.any {
            (it.key == "highway" && it.value in SMOOTHED_HIGHWAYS) ||
                    (it.key == "waterway" && it.value in SMOOTHED_WATERWAYS)
        }
    }

    companion object {
        private const val MIN_SMOOTHED_ZOOM: Byte = 12
        private val SMOOTHED_HIGHWAYS = setOf("path", "footway", "bridleway", "track", "cycleway")
        private val SMOOTHED_WATERWAYS = setOf("river", "stream", "canal")
    }
}

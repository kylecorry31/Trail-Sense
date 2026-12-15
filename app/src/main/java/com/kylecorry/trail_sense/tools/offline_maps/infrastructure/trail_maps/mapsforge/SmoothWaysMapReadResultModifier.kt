package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.trail_maps.mapsforge

import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.datastore.MapDataStore
import org.mapsforge.map.datastore.MapReadResult
import org.mapsforge.map.datastore.Way
import org.mapsforge.map.rendertheme.RenderContext

class SmoothWaysMapReadResultModifier : MapReadResultModifier {

    override fun process(
        renderContext: RenderContext,
        mapReadResult: MapReadResult,
        mapDataStore: MapDataStore
    ) {
        val tile = renderContext.rendererJob.tile
        if (tile.zoomLevel < MIN_ZOOM) {
            return
        }
        val mapSize = MercatorProjection.getMapSize(tile.zoomLevel, tile.tileSize)
        mapReadResult.ways.replaceAll { smooth(it, mapSize) }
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
        private const val MIN_ZOOM: Byte = 12
        private val SMOOTHED_HIGHWAYS = setOf("path", "footway", "bridleway", "track", "cycleway")
        private val SMOOTHED_WATERWAYS = setOf("river", "stream", "canal")
    }
}

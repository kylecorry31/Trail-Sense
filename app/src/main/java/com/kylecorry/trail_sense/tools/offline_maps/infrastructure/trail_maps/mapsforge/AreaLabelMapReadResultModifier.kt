package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.trail_maps.mapsforge

import androidx.collection.LruCache
import com.kylecorry.sol.math.MathExtensions.roundPlaces
import com.kylecorry.trail_sense.shared.andromeda_temp.getOrPutUnlockedProducer
import com.kylecorry.trail_sense.shared.concurrency.StripedLock
import org.mapsforge.core.model.Tag
import org.mapsforge.core.model.Tile
import org.mapsforge.map.datastore.MapDataStore
import org.mapsforge.map.datastore.MapReadResult
import org.mapsforge.map.datastore.PointOfInterest
import org.mapsforge.map.datastore.Way
import org.mapsforge.map.rendertheme.RenderContext

class AreaLabelMapReadResultModifier(
    val impactedAreas: Map<String, Set<String>>,
    val referenceZoomLevel: Byte,
    val minZoom: Byte = referenceZoomLevel
) : MapReadResultModifier {

    private val boundaryLabelNodes = LruCache<Tile, List<PointOfInterest>>(100)
    private val lock = StripedLock()

    override fun process(
        renderContext: RenderContext,
        mapReadResult: MapReadResult,
        mapDataStore: MapDataStore
    ) {
        val tile = renderContext.rendererJob.tile
        if (tile.zoomLevel < referenceZoomLevel || tile.zoomLevel < minZoom) {
            return
        }
        val tileBounds = tile.boundingBox
        getPointsOfInterest(tile, mapDataStore).filterTo(mapReadResult.pois) { tileBounds.contains(it.position) }
    }

    private fun isImpactedArea(tag: Tag): Boolean {
        return impactedAreas[tag.key]?.contains(tag.value) == true
    }

    private fun createPointsOfInterestFromWays(ways: List<Way>): List<PointOfInterest> {
        val clusters = getWayClusters(ways)
        return clusters.mapNotNull { cluster ->
            val template = cluster.first()
            val center = template.labelPosition ?: WayCentroidCalculator.calculate(cluster) ?: return@mapNotNull null
            PointOfInterest(
                template.layer,
                template.tags + AREA_LABEL_TAG,
                center
            )
        }
    }

    private fun getPointsOfInterest(tile: Tile, mapDataStore: MapDataStore): List<PointOfInterest> {
        val parent = getFullZoomTile(tile)
        return boundaryLabelNodes.getOrPutUnlockedProducer(parent, lock) {
            val areas = mapDataStore.readNamedWays(parent.aboveLeft, parent.belowRight, ::isImpactedArea)
            createPointsOfInterestFromWays(areas?.ways ?: emptyList())
                .distinctBy { it.position.latitude.roundPlaces(4) to it.position.longitude.roundPlaces(4) }
        }
    }

    private fun getFullZoomTile(tile: Tile): Tile {
        val shift = tile.zoomLevel - referenceZoomLevel
        if (shift == 0) return tile
        return Tile(tile.tileX shr shift, tile.tileY shr shift, referenceZoomLevel, tile.tileSize)
    }

    private fun getWayClusters(ways: List<Way>): List<List<Way>> {
        return ways
            .groupBy { it.tags.sortedBy { tag -> tag.key } }
            .flatMap { ConnectedWayClusterFinder.findClusters(it.value) }
    }

    companion object {
        private val AREA_LABEL_TAG = Tag("trail_sense_area_label", "yes")
    }
}

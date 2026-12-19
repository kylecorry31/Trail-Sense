package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.trail_maps.mapsforge

import org.mapsforge.core.graphics.GraphicFactory
import org.mapsforge.core.mapelements.MapElementContainer
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Tag
import org.mapsforge.core.model.Tile
import org.mapsforge.map.datastore.MapDataStore
import org.mapsforge.map.datastore.MapReadResult
import org.mapsforge.map.layer.labels.CachedMapDataStoreLabelStore
import org.mapsforge.map.model.DisplayModel
import org.mapsforge.map.rendertheme.RenderContext
import org.mapsforge.map.rendertheme.rule.RenderThemeFuture
import java.util.concurrent.ConcurrentHashMap

class ModifiedMapDataStoreLabelStore(
    private val dataStore: MapDataStore,
    renderThemeFuture: RenderThemeFuture,
    textScale: Float,
    displayModel: DisplayModel,
    graphicFactory: GraphicFactory,
    private val modifiers: List<MapReadResultModifier>
) : CachedMapDataStoreLabelStore(dataStore, renderThemeFuture, textScale, displayModel, graphicFactory) {

    private val failedTiles = ConcurrentHashMap.newKeySet<Int>()

    override fun getVisibleItems(upperLeft: Tile, lowerRight: Tile): List<MapElementContainer> {
        val items = super.getVisibleItems(upperLeft, lowerRight)
        forgetFailedTiles()
        return items
    }

    override fun processReadMapData(renderContext: RenderContext, mapReadResult: MapReadResult) {
        var completed = false
        try {
            modifiers.forEach { it.process(renderContext, mapReadResult, dataStore) }
            if (mapReadResult.pois.size > 1) {
                val seen = HashSet<Pair<LatLong, List<Tag>>>()
                mapReadResult.pois.removeIf { !seen.add(it.position to it.tags) }
            }
            super.processReadMapData(renderContext, mapReadResult)
            completed = true
        } finally {
            if (!completed) {
                failedTiles.add(renderContext.rendererJob.tile.hashCode())
            }
        }
    }

    // WHY: The mapsforge label store turns a failure into an empty label list and caches it, so a tile that failed once (for example when its render was interrupted) would stay unlabelled
    private fun forgetFailedTiles() {
        if (failedTiles.isEmpty()) {
            return
        }
        synchronized(sync) {
            val tileTasks = cache?.get()
            failedTiles.removeIf {
                tileTasks?.remove(it)
                true
            }
        }
    }
}

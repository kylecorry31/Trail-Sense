package com.kylecorry.trail_sense.shared.map_layers.tiles

import android.os.SystemClock
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.logging.Logger
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.IMapViewProjection
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.util.PriorityQueue
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write
import kotlin.math.log

class TileQueue {
    private val shouldLog = false
    private var changeListener: suspend (tile: ImageTile) -> Unit = {}
    private val loadingKeys = mutableSetOf<String>()
    private val loadingLock = ReentrantReadWriteLock()
    private val queuedKeys = mutableSetOf<String>()
    private val loadingCount = AtomicInteger(0)

    private val comparator = compareBy<ImageTile> { getPriority(it) }

    private val queue = LazyPriorityQueue(16, comparator)
    private val delayed = PriorityQueue<ImageTile>(compareBy { it.retryAfterMillis })

    @Volatile
    private var mapProjection: IMapViewProjection? = null

    @Volatile
    private var desiredTiles: Set<Tile>? = null

    fun setMapProjection(projection: IMapViewProjection) {
        mapProjection = projection
        queue.recalculatePriorities()
    }

    fun setDesiredTiles(tiles: List<Tile>) {
        desiredTiles = tiles.toSet()
    }

    fun enqueue(tile: ImageTile) {
        if (!tile.isLoadable() && tile.state != TileState.Error) {
            return
        }
        loadingLock.read {
            if (loadingKeys.contains(tile.key)) {
                return
            }
        }

        val shouldEnqueue = synchronized(queuedKeys) {
            queuedKeys.add(tile.key)
        }

        if (shouldEnqueue) {
            if (tile.state == TileState.Error) {
                synchronized(delayed) { delayed.add(tile) }
            } else {
                queue.enqueue(tile)
            }
        }
    }

    fun clear() {
        queue.clear()
        synchronized(delayed) { delayed.clear() }
        synchronized(queuedKeys) {
            queuedKeys.clear()
        }
        loadingLock.write {
            loadingKeys.clear()
            loadingCount.set(0)
        }
    }

    fun count(): Int {
        return queue.count() + synchronized(delayed) { delayed.size }
    }

    private fun dequeue(): ImageTile? {
        val tile = queue.dequeue().firstOrNull()
        if (tile != null) {
            synchronized(queuedKeys) {
                queuedKeys.remove(tile.key)
            }
        }
        return tile
    }

    /**
     * Loads queued tiles until the queue is empty. Failed tiles are retried by a later call.
     */
    suspend fun load(maxConcurrentLoads: Int) {
        if (desiredTiles == null) {
            return
        }
        releaseReadyTiles()
        if (queue.count() == 0) {
            return
        }
        coroutineScope {
            repeat(maxConcurrentLoads) {
                launch { loadQueuedTiles(maxConcurrentLoads) }
            }
        }
    }

    private suspend fun loadQueuedTiles(maxConcurrentLoads: Int) {
        var tile = startNextTile(maxConcurrentLoads)
        while (tile != null) {
            try {
                val start = if (shouldLog) SystemClock.elapsedRealtime() else 0L
                tile.load()
                if (shouldLog) {
                    getAppService<Logger>().debug(
                        "TileQueue",
                        "${tile.key} (${SystemClock.elapsedRealtime() - start}ms)",
                        writeToFile = false
                    )
                }
            } finally {
                stopLoading(tile.key)
            }
            onStateChange(tile)
            currentCoroutineContext().ensureActive()
            tile = startNextTile(maxConcurrentLoads)
        }
    }

    private fun startNextTile(maxConcurrentLoads: Int): ImageTile? {
        while (loadingCount.get() < maxConcurrentLoads) {
            val tile = dequeue() ?: return null
            val isDesired = desiredTiles?.contains(tile.tile) == true
            if (isDesired && tile.isLoadable() && startLoading(tile.key)) {
                return tile
            }
        }
        return null
    }

    private fun startLoading(key: String): Boolean {
        return loadingLock.write {
            loadingKeys.add(key).also {
                if (it) {
                    loadingCount.incrementAndGet()
                }
            }
        }
    }

    private fun stopLoading(key: String) {
        loadingLock.write {
            if (loadingKeys.remove(key)) {
                loadingCount.decrementAndGet()
            }
        }
    }

    private suspend fun onStateChange(tile: ImageTile) {
        if (tile.state == TileState.Error) {
            enqueue(tile)
        }
        changeListener(tile)
    }

    private fun releaseReadyTiles() {
        val ready = synchronized(delayed) {
            buildList {
                while (delayed.peek()?.isLoadable() == true) {
                    add(delayed.remove())
                }
            }
        }
        ready.forEach { queue.enqueue(it) }
    }

    fun getLoadingCount(): Int {
        return loadingCount.get()
    }

    /**
     * True when there is nothing left to load right now. Failed tiles waiting to be retried do not count, since they
     * may never load.
     */
    fun isEmpty(): Boolean {
        return queue.count() == 0 && getLoadingCount() == 0
    }

    private fun getPriority(tile: ImageTile): Double {
        val projection = mapProjection ?: return 0.0
        val center = projection.toPixels(projection.center)
        val tileCenter = projection.toPixels(tile.tile.getCenter())
        val distance = center.distanceTo(tileCenter)
        val resolution = tile.tile.getResolution()
        // WHY: Priority formula from OpenLayers https://github.com/openlayers/openlayers/blob/main/src/ol/TileQueue.js
        return 65536 * log(resolution, 10.0) + distance / resolution
    }

    fun setChangeListener(listener: suspend (tile: ImageTile) -> Unit) {
        changeListener = listener
    }

}

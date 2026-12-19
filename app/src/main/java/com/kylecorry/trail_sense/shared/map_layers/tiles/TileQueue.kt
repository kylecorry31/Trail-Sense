package com.kylecorry.trail_sense.shared.map_layers.tiles

import android.os.SystemClock
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.logging.Logger
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.IMapViewProjection
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.PriorityQueue
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write
import kotlin.math.log

class TileQueue {
    private val shouldLog = false
    private val workAvailable = Channel<Unit>(Channel.CONFLATED)
    private var changeListener: suspend (tile: ImageTile) -> Unit = {}
    private val loadingKeys = mutableSetOf<String>()
    private val loadingLock = ReentrantReadWriteLock()
    private val queuedKeys = mutableSetOf<String>()
    private val loadingCount = AtomicInteger(0)

    private val queue = LazyPriorityQueue<PendingTile>(16) { first, second ->
        val view = viewport
        first.priority(view).compareTo(second.priority(view))
    }
    private val delayed = PriorityQueue<ImageTile>(compareBy { it.retryAfterMillis })

    @Volatile
    private var viewport: Viewport? = null

    @Volatile
    private var desiredTiles: Set<Tile>? = null

    fun setMapProjection(projection: IMapViewProjection) {
        viewport = Viewport(projection)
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
                queue.enqueue(PendingTile(tile))
            }
        }
    }

    fun requestLoad() {
        if (queue.count() > 0) {
            workAvailable.trySend(Unit)
        }
    }

    suspend fun awaitWork() {
        val retryAt = synchronized(delayed) { delayed.peek()?.retryAfterMillis }
        if (retryAt == null) {
            workAvailable.receive()
        } else {
            withTimeoutOrNull(retryAt - System.currentTimeMillis()) { workAvailable.receive() }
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
        val tile = queue.dequeueOne()?.image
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
        ready.forEach { queue.enqueue(PendingTile(it)) }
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

    private class Viewport(val projection: IMapViewProjection) {
        val center = projection.toPixels(projection.center)
    }

    private class PendingTile(val image: ImageTile) {
        private var lastView: Viewport? = null
        private var priority = 0.0

        fun priority(view: Viewport?): Double {
            if (view == null) return 0.0
            if (view !== lastView) {
                val center = image.tile.getCenter()
                val distance = view.center.distanceTo(view.projection.toPixels(center))
                val resolution = image.tile.getResolution(center.latitude)
                // WHY: Priority formula from OpenLayers https://github.com/openlayers/openlayers/blob/main/src/ol/TileQueue.js
                priority = 65536 * log(resolution, 10.0) + distance / resolution
                lastView = view
            }
            return priority
        }
    }

    fun setChangeListener(listener: suspend (tile: ImageTile) -> Unit) {
        changeListener = listener
    }

}

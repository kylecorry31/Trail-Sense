package com.kylecorry.trail_sense.shared.canvas.tiles

import android.graphics.Bitmap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class BitmapBlockCache(private val maxBytes: Int) {

    data class Key(val source: Any, val x: Int, val y: Int, val sampleSize: Int)

    private val blocks = LinkedHashMap<Key, Bitmap>(16, 0.75f, true)
    private val blocksLock = Mutex()
    private val loadLocks = List(PARALLEL_LOADS) { Mutex() }

    /**
     * @param action uses the block, which may be recycled as soon as the action returns
     * @return false if the block could not be loaded
     */
    suspend fun use(
        key: Key,
        load: suspend () -> Bitmap?,
        action: (Bitmap) -> Unit
    ): Boolean {
        if (useCached(key, action)) {
            return true
        }

        return loadLocks[key.hashCode().mod(loadLocks.size)].withLock {
            if (useCached(key, action)) {
                return@withLock true
            }
            val block = load() ?: return@withLock false
            blocksLock.withLock {
                blocks[key] = block
                removeOldest(key)
                action(block)
            }
            true
        }
    }

    suspend fun remove(source: Any) = blocksLock.withLock {
        blocks.keys.filter { it.source === source }.forEach { blocks.remove(it)?.recycle() }
    }

    private suspend fun useCached(key: Key, action: (Bitmap) -> Unit): Boolean {
        return blocksLock.withLock {
            val block = blocks[key] ?: return@withLock false
            action(block)
            true
        }
    }

    private fun removeOldest(newest: Key) {
        var totalBytes = blocks.values.sumOf { it.allocationByteCount }
        val oldest = blocks.keys.filter { it != newest }
        for (key in oldest) {
            if (totalBytes <= maxBytes) {
                return
            }
            val block = blocks.remove(key) ?: continue
            totalBytes -= block.allocationByteCount
            block.recycle()
        }
    }

    companion object {
        private const val PARALLEL_LOADS = 4
    }
}

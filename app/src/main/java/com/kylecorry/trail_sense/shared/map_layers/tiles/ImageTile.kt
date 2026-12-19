package com.kylecorry.trail_sense.shared.map_layers.tiles

import android.graphics.Bitmap
import kotlinx.coroutines.CancellationException
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.write

class ImageTile(
    val key: String,
    val tile: Tile,
    @Volatile private var image: Bitmap? = null,
    state: TileState = TileState.Idle,
    private val shouldFadeIn: Boolean = true,
    val owner: String = "",
    private val errorRetryDelayMillis: Long = 10_000L,
    loadFunction: (suspend () -> Bitmap?)?
) {

    private val imageLock = ReentrantReadWriteLock()
    private val stateLock = Any()
    private var latestLoad = 0

    @Volatile
    private var _loadFunction: (suspend () -> Bitmap?)? = loadFunction

    @Volatile
    var state: TileState = state
        private set

    @Volatile
    internal var retryAfterMillis = 0L
        private set

    fun isLoadable(): Boolean {
        return state == TileState.Idle || state == TileState.Stale ||
                (state == TileState.Error && System.currentTimeMillis() >= retryAfterMillis)
    }

    @Volatile
    var loadingStartTime: Long? = null
    fun getAlpha(): Int {
        if (!shouldFadeIn) {
            return 255
        }
        return loadingStartTime?.let { startTime ->
            val elapsed = System.currentTimeMillis() - startTime
            if (elapsed >= 250) {
                255
            } else {
                val t = elapsed / 250f
                (t * t * t * 255).toInt().coerceIn(0, 255)
            }
        } ?: 255
    }

    fun isFadingIn(): Boolean {
        return getAlpha() != 255
    }

    fun hasImage(): Boolean {
        return image != null
    }

    fun setLoader(loader: (suspend () -> Bitmap?)) {
        _loadFunction = loader
    }

    fun invalidate() {
        _loadFunction = null
        synchronized(stateLock) {
            state = TileState.Stale
        }
    }

    suspend fun load() {
        var wasIdle = false
        var loadId = 0
        val loader = synchronized(stateLock) {
            val loadFn = _loadFunction
            if (loadFn == null) {
                state = TileState.Stale
                return
            }
            wasIdle = state == TileState.Idle
            state = TileState.Loading
            loadId = ++latestLoad
            loadFn
        }

        var hasImage = false
        var wasSuccess = false
        try {
            val newImage = loader.invoke()
            hasImage = newImage != null
            replaceImage(loadId, newImage)
            wasSuccess = true
        } catch (e: CancellationException) {
            synchronized(stateLock) {
                if (loadId == latestLoad) {
                    state = TileState.Stale
                }
            }
            throw e
        } catch (e: Throwable) {
            e.printStackTrace()
            replaceImage(loadId, null)
        }
        if (wasIdle) {
            loadingStartTime = System.currentTimeMillis()
        }

        synchronized(stateLock) {
            if (loadId != latestLoad || state == TileState.Stale) {
                return
            }
            if (!wasSuccess) {
                retryAfterMillis = System.currentTimeMillis() + errorRetryDelayMillis
            }
            state = when {
                wasSuccess && hasImage -> TileState.Loaded
                wasSuccess -> TileState.Empty
                else -> TileState.Error
            }
        }
    }

    private fun replaceImage(loadId: Int, newImage: Bitmap?) {
        imageLock.write {
            if (synchronized(stateLock) { loadId != latestLoad }) {
                newImage?.recycle()
                return
            }
            image?.recycle()
            image = newImage
        }
    }

    /**
     * Attempts to obtain a read lock on the image. If a write lock is active, this will call the block with null.
     * Otherwise, the block will be called with the current image (if any) under a read lock.
     *
     * The contents of image bitmap may be modified in block, though it should be avoided if possible and done in a way
     * that doesn't impact other readers. Changes may be overridden, so use with caution.
     */
    internal inline fun withImage(block: (image: Bitmap?) -> Unit) {
        val readLock = imageLock.readLock()
        if (!readLock.tryLock()) {
            block(null)
            return
        }
        try {
            block(image)
        } finally {
            readLock.unlock()
        }
    }

    fun recycle() {
        imageLock.write {
            image?.recycle()
            image = null
            synchronized(stateLock) {
                state = TileState.Idle
            }
        }
    }
}

enum class TileState {
    Idle,
    Loading,
    Loaded,
    Error,
    Empty,
    Stale
}

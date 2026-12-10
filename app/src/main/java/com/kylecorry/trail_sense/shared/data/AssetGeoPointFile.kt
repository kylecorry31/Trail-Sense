package com.kylecorry.trail_sense.shared.data

import com.kylecorry.trail_sense.shared.andromeda_temp.geopoint.GeoPointFile
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/**
 * A geo point file in the assets, which is opened on first use and then kept open
 */
class AssetGeoPointFile(
    private val path: String,
    private val type: String,
    private val cachedBlocks: Int = GeoPointFile.DEFAULT_CACHED_BLOCKS
) {

    private val mutex = Mutex()
    private var file: GeoPointFile? = null
    private var isUnusable = false

    /**
     * @return null if the file can't be read or isn't of the expected type
     */
    @Suppress("SwallowedException")
    suspend fun get(): GeoPointFile? = mutex.withLock {
        file?.let { return@withLock it }
        if (isUnusable) {
            return@withLock null
        }
        val opened = try {
            GeoPointFile.open(AssetByteRangeReader(path), cachedBlocks)
        } catch (e: IOException) {
            return@withLock null
        }
        if (opened?.getStringProperty("type") != type) {
            opened?.close()
            isUnusable = true
            return@withLock null
        }
        file = opened
        opened
    }

    /**
     * Frees the points read so far, keeping the file open.
     */
    suspend fun clearCache() {
        mutex.withLock { file }?.clearCache()
    }

}

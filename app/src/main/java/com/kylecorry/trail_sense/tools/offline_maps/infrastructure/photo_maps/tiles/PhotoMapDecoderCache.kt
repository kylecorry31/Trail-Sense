package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.photo_maps.tiles

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.core.tryOrDefault
import com.kylecorry.trail_sense.shared.canvas.tiles.BitmapBlockCache
import com.kylecorry.trail_sense.shared.canvas.tiles.BlockCachedRegionDecoder
import com.kylecorry.trail_sense.shared.canvas.tiles.ImageRegionDecoder
import com.kylecorry.trail_sense.shared.canvas.tiles.PdfImageRegionDecoder
import com.kylecorry.trail_sense.shared.canvas.tiles.RegionDecoder
import com.kylecorry.trail_sense.shared.extensions.toAndroidSize
import com.kylecorry.trail_sense.shared.io.FileSubsystem
import com.kylecorry.trail_sense.tools.offline_maps.domain.photo_maps.PhotoMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

class PhotoMapDecoderCache {
    private val loaders = ConcurrentHashMap<LoaderKey, RegionDecoder>()
    private val mutexes = ConcurrentHashMap<PhotoMap, Mutex>()
    private val blocks = BitmapBlockCache(MAX_BLOCK_BYTES)
    private val files = DependencyRegistry.get<FileSubsystem>()

    private fun getLock(map: PhotoMap): Mutex {
        return mutexes.getOrPut(map) { Mutex() }
    }

    private suspend fun getPdfLoader(
        context: Context,
        map: PhotoMap
    ): RegionDecoder {
        val key = LoaderKey(map, true)
        loaders[key]?.let { return it }

        return getLock(map).withLock {
            loaders[key]?.let { return it }
            val decoder = PdfImageRegionDecoder(Bitmap.Config.ARGB_8888)
            decoder.init(context, files.uri(checkNotNull(map.pdfFile).path))
            loaders[key] = decoder
            decoder
        }
    }

    private suspend fun getImageLoader(
        context: Context,
        map: PhotoMap
    ): RegionDecoder {
        val key = LoaderKey(map, false)
        loaders[key]?.let { return it }

        return getLock(map).withLock {
            loaders[key]?.let { return it }
            val imageDecoder = ImageRegionDecoder(context, Bitmap.Config.ARGB_8888)

            if (map.imageFile.isAsset) {
                imageDecoder.initFromAsset(map.imageFile.path.removePrefix(FileSubsystem.SCHEME_ASSETS))
            } else {
                imageDecoder.init(files.uri(map.imageFile.path))
            }

            val decoder = BlockCachedRegionDecoder(
                imageDecoder,
                map.unrotatedSize(usePdf = false).toAndroidSize(),
                blocks
            )
            loaders[key] = decoder
            decoder
        }
    }

    suspend fun decodeRegion(
        context: Context,
        map: PhotoMap,
        region: Rect,
        sampleSize: Int,
        isPdf: Boolean
    ): Bitmap? {
        return tryOrDefault(null) {
            val loader = if (isPdf) {
                getPdfLoader(context, map)
            } else {
                getImageLoader(context, map)
            }
            loader.decodeRegionSuspend(region, sampleSize)
        }
    }

    suspend fun recycleInactive(activeMaps: List<PhotoMap>) {
        val activeSet = activeMaps.toSet()

        loaders.keys
            .filter { it.map !in activeSet }
            .forEach { key ->
                getLock(key.map).withLock {
                    loaders.remove(key)?.recycleSuspend()
                    mutexes.remove(key.map)
                }
            }
    }

    private data class LoaderKey(val map: PhotoMap, val isPdf: Boolean)

    companion object {
        private const val MAX_BLOCK_BYTES = 16 * 1024 * 1024
    }
}

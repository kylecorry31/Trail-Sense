package com.kylecorry.trail_sense.shared.canvas.tiles

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.net.Uri
import com.kylecorry.luna.cache.CoroutineObjectPool
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.luna.cache.use

class ImageRegionDecoder(
    private val context: Context,
    private val bitmapConfig: Bitmap.Config = Bitmap.Config.RGB_565,
    maxDecoders: Int = 2
) : RegionDecoder {

    private val pool = CoroutineObjectPool(maxDecoders, cleanup = { it.recycle() }) {
        createDecoder()
    }
    private var uri: Uri? = null
    private var assetPath: String? = null

    fun init(uri: Uri) {
        this.uri = uri
        assetPath = null
    }

    fun initFromAsset(assetPath: String) {
        uri = null
        this.assetPath = assetPath
    }

    private fun createDecoder(): BitmapRegionDecoder {
        val imageUri = uri
        val path = assetPath
        val decoder = when {
            imageUri != null -> BitmapRegionDecoderFactory.create(context, imageUri)
            path != null -> context.assets.open(path).use { BitmapRegionDecoderFactory.create(it) }
            else -> null
        }
        return decoder ?: error("Failed to create BitmapRegionDecoder")
    }

    override suspend fun decodeRegionSuspend(sRect: Rect, sampleSize: Int): Bitmap? = onIO {
        pool.use { decoder ->
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = bitmapConfig
            }
            decoder.decodeRegion(sRect, options)
        }
    }

    override suspend fun recycleSuspend() {
        pool.close()
    }
}

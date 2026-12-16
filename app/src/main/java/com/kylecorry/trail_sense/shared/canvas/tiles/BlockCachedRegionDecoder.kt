package com.kylecorry.trail_sense.shared.canvas.tiles

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.util.Size
import androidx.core.graphics.createBitmap

// WHY: Lossy WebP decodes the entire image for any region, so large blocks are shared between nearby regions
class BlockCachedRegionDecoder(
    private val decoder: RegionDecoder,
    private val imageSize: Size,
    private val cache: BitmapBlockCache,
    private val blockSize: Int = 1024
) : RegionDecoder {

    /**
     * @param sRect the region to decode, where the left and top are multiples of the sample size
     */
    override suspend fun decodeRegionSuspend(sRect: Rect, sampleSize: Int): Bitmap? {
        val image = createBitmap(
            (sRect.width() / sampleSize).coerceAtLeast(1),
            (sRect.height() / sampleSize).coerceAtLeast(1)
        )
        val canvas = Canvas(image)
        val left = sRect.left / sampleSize
        val top = sRect.top / sampleSize

        for (y in top / blockSize..(top + image.height - 1) / blockSize) {
            for (x in left / blockSize..(left + image.width - 1) / blockSize) {
                val wasDrawn = cache.use(
                    BitmapBlockCache.Key(this, x, y, sampleSize),
                    { decoder.decodeRegionSuspend(getBlockRegion(x, y, sampleSize), sampleSize) }
                ) {
                    canvas.drawBitmap(
                        it,
                        (x * blockSize - left).toFloat(),
                        (y * blockSize - top).toFloat(),
                        null
                    )
                }
                if (!wasDrawn) {
                    image.recycle()
                    return null
                }
            }
        }

        return image
    }

    override suspend fun recycleSuspend() {
        cache.remove(this)
        decoder.recycleSuspend()
    }

    private fun getBlockRegion(x: Int, y: Int, sampleSize: Int): Rect {
        val size = blockSize * sampleSize
        return Rect(
            x * size,
            y * size,
            ((x + 1) * size).coerceAtMost(imageSize.width),
            ((y + 1) * size).coerceAtMost(imageSize.height)
        )
    }
}

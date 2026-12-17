package com.kylecorry.trail_sense.shared.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.util.Size
import com.kylecorry.andromeda.bitmaps.BitmapUtils
import com.kylecorry.andromeda.bitmaps.BitmapUtils.use
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.trail_sense.shared.canvas.tiles.BitmapRegionDecoderFactory

class SingleImageReader(
    private val imageSize: Size,
    private val streamable: InputStreamable,
) : ImageReader {
    override fun getSize(): Size {
        return imageSize
    }

    override suspend fun getRegion(bounds: Rect, config: Bitmap.Config): Bitmap? = onIO {
        val decoder = createDecoder() ?: return@onIO null
        try {
            val rect = BitmapUtils.getExactRegion(bounds, imageSize)
            val bitmap = decoder.decodeRegion(
                rect,
                BitmapFactory.Options().also { it.inPreferredConfig = config }
            ) ?: return@onIO null

            if (bitmap.width <= 0 || bitmap.height <= 0) {
                bitmap.recycle()
                return@onIO null
            }

            if (rect != bounds) {
                var cropped: Bitmap? = null
                bitmap.use {
                    cropped = Bitmap.createBitmap(
                        bitmap,
                        bounds.left - rect.left,
                        bounds.top - rect.top,
                        bounds.width(),
                        bounds.height()
                    )
                }
                cropped
            } else {
                bitmap
            }
        } finally {
            decoder.recycle()
        }
    }

    private suspend fun createDecoder(): BitmapRegionDecoder? {
        val file = streamable.getFileDescriptor()
        return if (file != null) {
            file.use { BitmapRegionDecoderFactory.create(it) }
        } else {
            streamable.getInputStream()?.use { BitmapRegionDecoderFactory.create(it) }
        }
    }
}

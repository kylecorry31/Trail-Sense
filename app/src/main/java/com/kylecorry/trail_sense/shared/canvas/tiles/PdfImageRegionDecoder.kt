package com.kylecorry.trail_sense.shared.canvas.tiles

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Point
import android.graphics.Rect
import android.net.Uri
import android.util.Size
import androidx.core.graphics.toRectF
import com.kylecorry.andromeda.core.math.MathUtils
import com.kylecorry.andromeda.pdf.PDFRenderer2
import com.kylecorry.andromeda.views.subscaleview.decoder.ImageRegionDecoder
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.trail_sense.tools.offline_maps.domain.photo_maps.PhotoMap

class PdfImageRegionDecoder(private val bitmapConfig: Bitmap.Config? = null) : ImageRegionDecoder,
    RegionDecoder {

    private lateinit var renderer: PDFRenderer2

    override fun init(
        context: Context?,
        uri: Uri
    ): Point {
        renderer = PDFRenderer2(context!!, uri, 1f, bitmapConfig ?: Bitmap.Config.RGB_565)
        val size = renderer.getSize()
        val scaledSize = MathUtils.scaleToBounds(
            size,
            Size(PhotoMap.DESIRED_PDF_SIZE, PhotoMap.DESIRED_PDF_SIZE)
        )
        val scale = scaledSize.width.toFloat() / size.width.toFloat()
        renderer = PDFRenderer2(context, uri, scale, bitmapConfig ?: Bitmap.Config.RGB_565)
        return Point(scaledSize.width, scaledSize.height)
    }

    override fun decodeRegion(
        sRect: Rect,
        sampleSize: Int
    ): Bitmap {
        val scaledSize = Size(
            (sRect.width() / sampleSize).coerceAtLeast(1),
            (sRect.height() / sampleSize).coerceAtLeast(1)
        )
        return renderer.toBitmap(
            scaledSize,
            srcRegion = sRect.toRectF()
        )!!
    }

    override fun isReady(): Boolean {
        return this::renderer.isInitialized
    }

    override fun recycle() {
        renderer.close()
    }

    override suspend fun decodeRegionSuspend(
        sRect: Rect,
        sampleSize: Int
    ): Bitmap = onIO {
        decodeRegion(sRect, sampleSize)
    }

    override suspend fun recycleSuspend() = onIO {
        renderer.close()
    }

}

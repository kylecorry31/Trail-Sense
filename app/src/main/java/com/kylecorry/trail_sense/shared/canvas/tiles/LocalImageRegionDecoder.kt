package com.kylecorry.trail_sense.shared.canvas.tiles

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Point
import android.graphics.Rect
import android.net.Uri
import com.kylecorry.andromeda.views.subscaleview.SubsamplingScaleImageView
import com.kylecorry.andromeda.views.subscaleview.decoder.ImageRegionDecoder

class LocalImageRegionDecoder(bitmapConfig: Bitmap.Config? = null) : ImageRegionDecoder {

    private val bitmapConfig = bitmapConfig
        ?: SubsamplingScaleImageView.getPreferredBitmapConfig()
        ?: Bitmap.Config.RGB_565

    @Volatile
    private var decoder: BitmapRegionDecoder? = null

    override fun init(context: Context, uri: Uri): Point {
        val newDecoder = checkNotNull(BitmapRegionDecoderFactory.create(context, uri))
        decoder = newDecoder
        return Point(newDecoder.width, newDecoder.height)
    }

    override fun decodeRegion(sRect: Rect, sampleSize: Int): Bitmap {
        val options = BitmapFactory.Options().also {
            it.inSampleSize = sampleSize
            it.inPreferredConfig = bitmapConfig
        }
        return checkNotNull(checkNotNull(decoder).decodeRegion(sRect, options))
    }

    override fun isReady(): Boolean {
        return decoder?.isRecycled == false
    }

    override fun recycle() {
        decoder?.recycle()
        decoder = null
    }
}

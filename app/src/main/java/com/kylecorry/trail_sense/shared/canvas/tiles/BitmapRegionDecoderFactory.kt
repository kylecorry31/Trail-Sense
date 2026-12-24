package com.kylecorry.trail_sense.shared.canvas.tiles

import android.content.Context
import android.graphics.BitmapRegionDecoder
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.FileInputStream
import java.io.InputStream

object BitmapRegionDecoderFactory {

    fun create(context: Context, uri: Uri): BitmapRegionDecoder? {
        return context.contentResolver.openFileDescriptor(uri, "r")?.use { create(it) }
    }

    fun create(file: ParcelFileDescriptor): BitmapRegionDecoder? {
        // WHY: Android 7 never unmaps the files of decoders created from a file descriptor
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return create(FileInputStream(file.fileDescriptor))
        }

        // WHY: Decoders created from a stream keep a copy of the whole file in memory
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            BitmapRegionDecoder.newInstance(file)
        } else {
            @Suppress("DEPRECATION")
            BitmapRegionDecoder.newInstance(file.fileDescriptor, false)
        }
    }

    fun create(stream: InputStream): BitmapRegionDecoder? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            BitmapRegionDecoder.newInstance(stream)
        } else {
            @Suppress("DEPRECATION")
            BitmapRegionDecoder.newInstance(stream, false)
        }
    }
}

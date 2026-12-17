package com.kylecorry.trail_sense.shared.data

import android.os.ParcelFileDescriptor
import java.io.InputStream

fun interface InputStreamable {
    suspend fun getInputStream(): InputStream?

    /**
     * @return the file descriptor or null if this is not a standalone file
     */
    suspend fun getFileDescriptor(): ParcelFileDescriptor? {
        return null
    }
}

package com.kylecorry.trail_sense.shared.data

import android.os.ParcelFileDescriptor
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.trail_sense.shared.io.FileSubsystem
import java.io.InputStream

class LocalInputStreamable(private val assetPath: String) : InputStreamable {
    override suspend fun getInputStream(): InputStream? {
        val files = DependencyRegistry.get<FileSubsystem>()
        return files.get(assetPath).inputStream()
    }

    override suspend fun getFileDescriptor(): ParcelFileDescriptor? {
        val files = DependencyRegistry.get<FileSubsystem>()
        return ParcelFileDescriptor.open(files.get(assetPath), ParcelFileDescriptor.MODE_READ_ONLY)
    }
}

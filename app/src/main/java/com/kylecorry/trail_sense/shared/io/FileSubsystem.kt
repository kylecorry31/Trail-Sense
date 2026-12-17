package com.kylecorry.trail_sense.shared.io

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.AssetFileDescriptor
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Size
import android.webkit.MimeTypeMap
import androidx.core.net.toUri
import com.kylecorry.andromeda.bitmaps.BitmapUtils
import com.kylecorry.andromeda.core.system.Intents
import com.kylecorry.andromeda.core.tryOrDefault
import com.kylecorry.andromeda.core.tryOrNothing
import com.kylecorry.andromeda.files.AssetFileSystem
import com.kylecorry.andromeda.files.ExternalFileSystem
import com.kylecorry.andromeda.files.FileSaver
import com.kylecorry.andromeda.files.LocalFileSystem
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.andromeda_temp.ImageSaver
import com.kylecorry.trail_sense.shared.debugging.ifDebug
import com.kylecorry.trail_sense.shared.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID


class FileSubsystem private constructor(private val context: Context) {

    private val external = ExternalFileSystem(context)
    private val local = LocalFileSystem(context)
    private val assetFiles = AssetFileSystem(context)
    private val replaceLock = Mutex()

    fun bitmap(path: String, maxWidth: Int, maxHeight: Int): Bitmap? {
        return bitmap(path, Size(maxWidth, maxHeight))
    }

    fun drawable(path: String, maxSize: Size? = null): Drawable? {
        return if (path.startsWith(SCHEME_ASSETS)) {
            context.assets.open(path.replace(SCHEME_ASSETS, "")).use {
                Drawable.createFromStream(it, null)
            }
        } else {
            Drawable.createFromPath(get(path).path)
        }
    }

    fun bitmap(path: String, maxSize: Size? = null): Bitmap? {
        if (path.startsWith(SCHEME_ASSETS)) {
            context.assets.open(path.replace(SCHEME_ASSETS, "")).use {
                return BitmapFactory.decodeStream(it)
            }
        }

        return if (maxSize != null) {
            if (maxSize.width <= 0 || maxSize.height <= 0) {
                return null
            }
            BitmapUtils.decodeBitmapScaled(get(path).path, maxSize.width, maxSize.height)
        } else {
            BitmapFactory.decodeFile(get(path).path)
        }
    }

    fun get(path: String, create: Boolean = false): File {
        return local.getFile(path, create)
    }

    fun getDirectory(path: String, create: Boolean = false): File {
        return local.getDirectory(path, create)
    }

    fun list(path: String): List<File> {
        return local.list(path)
    }

    fun delete(path: String) {
        local.delete(path)
    }

    suspend fun stream(uri: Uri): InputStream? = onIO {
        external.stream(uri)
    }

    suspend fun write(uri: Uri, data: String): Boolean = onIO {
        external.write(uri, data)
    }

    suspend fun read(uri: Uri): String? = onIO {
        external.read(uri)
    }

    suspend fun readAsset(path: String): String? = onIO {
        assetFiles.read(path)
    }

    suspend fun streamAsset(path: String): InputStream? = onIO {
        assetFiles.stream(path)
    }

    suspend fun openAssetDescriptor(path: String): AssetFileDescriptor = onIO {
        context.assets.openFd(path)
    }

    suspend fun output(uri: Uri): OutputStream? = onIO {
        external.outputStream(uri)
    }

    suspend fun save(
        path: String,
        bitmap: Bitmap,
        quality: Int = 90,
        recycleOnSave: Boolean = false
    ) = onIO {
        try {
            // WHY: Image decoders memory map the file, so changing it in place while one is open crashes the app
            replaceFile(path) { out -> ImageSaver().save(bitmap, out, quality) }
        } finally {
            if (recycleOnSave) {
                bitmap.recycle()
            }
        }
    }

    private suspend fun replaceFile(path: String, write: (OutputStream) -> Unit) = replaceLock.withLock {
        val temp = createTemp("tmp")
        try {
            FileOutputStream(temp).use(write)
            if (!temp.renameTo(get(path, create = true))) {
                throw IOException("Unable to replace file")
            }
        } finally {
            temp.delete()
        }
    }

    suspend fun rename(
        fromPath: String,
        toPath: String
    ): Boolean = onIO {
        val renamed = get(toPath)
        get(fromPath).renameTo(renamed)
    }

    fun imageSize(path: String): Size {
        return tryOrDefault(Size(0, 0)) {
            val file = get(path)
            BitmapUtils.getBitmapSize(file.path) ?: Size(0, 0)
        }

    }

    fun size(path: String): Long {
        return tryOrDefault(0L) {
            if (isExternal(path)) {
                context.contentResolver.openFileDescriptor(path.toUri(), "r")
                    ?.use { it.statSize } ?: 0L
            } else {
                get(path).length()
            }
        }
    }

    fun isExternal(path: String): Boolean {
        return path.startsWith(SCHEME_CONTENT)
    }

    fun canRead(path: String): Boolean {
        return if (isExternal(path)) {
            canRead(path.toUri()).canRead
        } else {
            get(path).isFile
        }
    }

    suspend fun fileInputStream(path: String): FileInputStream? = onIO {
        tryOrDefault(null) {
            if (isExternal(path)) {
                context.contentResolver.openFileDescriptor(path.toUri(), "r")?.let {
                    ParcelFileDescriptor.AutoCloseInputStream(it)
                }
            } else {
                FileInputStream(get(path))
            }
        }
    }

    fun acceptPersistentAccess(uri: Uri) {
        Intents.acceptPersistentUri(context, uri, takeRead = true, takeWrite = false)
    }

    fun releasePersistentAccess(uri: Uri) {
        tryOrNothing {
            context.contentResolver.releasePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    fun uri(path: String, create: Boolean = false): Uri {
        return get(path, create).toUri()
    }

    data class CanReadResult(val canRead: Boolean, val deniedByPackage: String? = null)

    fun canRead(uri: Uri): CanReadResult {
        return try {
            CanReadResult(context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val packageName = if (e is SecurityException) {
                // WHY: The exception message looks like "com.android.externalstorage has no access"
                val regex = Regex("""([\w.]+) has no access""")
                regex.find(e.message.orEmpty())?.groupValues?.get(1)
            } else {
                null
            }

            if (e is SecurityException) {
                getAppService<Logger>().warn(TAG, "No read access to file (denied by: $packageName)")
            } else {
                getAppService<Logger>().error(TAG, "Error thrown while checking if file can be read", e)
            }

            return CanReadResult(false, packageName)
        }
    }

    suspend fun copyToLocal(uri: Uri, directory: String, destinationName: String? = null): File? =
        onIO {
            val filename = if (destinationName != null) {
                "$directory/$destinationName"
            } else {
                val type = context.contentResolver.getType(uri)
                val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(type)
                "$directory/${UUID.randomUUID()}.$extension"
            }
            val file = get(filename, true)

            try {
                val stream = stream(uri) ?: return@onIO null
                val saver = FileSaver()
                saver.save(stream, file)
            } catch (e: Exception) {
                return@onIO null
            }

            file
        }

    suspend fun copyToTemp(from: Uri): File? {
        return copyToLocal(from, TEMP_DIR)
    }

    suspend fun clearTemp() = onIO {
        replaceLock.withLock {
            local.delete(TEMP_DIR, true)
        }
    }

    suspend fun createTemp(extension: String): File = onIO {
        val filename = "${TEMP_DIR}/${UUID.randomUUID()}.$extension"
        get(filename, true)
    }

    fun getLocalPath(file: File): String {
        return local.getRelativePath(file)
    }

    fun getMimeType(uri: Uri): String? {
        return external.getMimeType(uri)
    }

    fun getFileName(
        uri: Uri,
        withExtension: Boolean = true,
        fallbackToPathName: Boolean = true
    ): String? {
        return external.getFileName(uri, withExtension, fallbackToPathName)
    }

    fun writeDebug(filename: String, text: String) {
        ifDebug {
            local.write("debug/$filename", text)
        }
    }

    companion object {
        private const val TAG = "FileSubsystem"
        const val SCHEME_CONTENT = "content://"
        const val SCHEME_ASSETS = "android-assets://"
        private const val TEMP_DIR = "tmp"

        @SuppressLint("StaticFieldLeak")
        private var instance: FileSubsystem? = null

        @Synchronized
        fun getInstance(context: Context): FileSubsystem {
            if (instance == null) {
                instance = FileSubsystem(context.applicationContext)
            }
            return instance!!
        }

    }

}

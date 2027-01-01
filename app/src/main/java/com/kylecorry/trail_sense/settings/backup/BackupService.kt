package com.kylecorry.trail_sense.settings.backup

import android.content.Context
import android.net.Uri
import com.kylecorry.andromeda.core.system.AppData
import com.kylecorry.andromeda.core.system.Package
import com.kylecorry.andromeda.files.CacheFileSystem
import com.kylecorry.andromeda.files.ZipFile
import com.kylecorry.andromeda.files.ZipLimits
import com.kylecorry.andromeda.files.ZipUtils
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.main.persistence.AppDatabase
import com.kylecorry.trail_sense.receivers.TrailSenseServiceUtils
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.io.FileMoves
import com.kylecorry.trail_sense.shared.io.FileSubsystem
import com.kylecorry.trail_sense.shared.map_layers.tiles.infrastructure.persistance.CachedTileRepo
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException

class BackupService(
    private val context: Context,
    private val fileSubsystem: FileSubsystem = FileSubsystem.getInstance(context),
    private val availableBytes: () -> Long = { context.filesDir.usableSpace }
) {

    /**
     * Backs up the app data to the given destination zip file
     * @param destination the destination file - must be a zip file
     * @return false if the destination could not be opened
     */
    suspend fun backup(destination: Uri): Boolean = onIO {
        backupLock.withLock { createBackup(destination) }
    }

    private suspend fun createBackup(destination: Uri): Boolean {
        val preferences = getAppService<UserPreferences>()
        deleteVersionFiles()

        val filesToBackup = getFilesToBackup().toMutableList()

        val appVersionFile =
            File(context.filesDir, "app-version-${Package.getVersionCode(context)}.txt")
        appVersionFile.createNewFile()
        filesToBackup.add(0, appVersionFile)

        try {
            // WHY: Checkpoint the DB so recent writes are not lost from the backup
            AppDatabase.createCheckpoint(context)

            val excludedFiles = listOf(
                fileSubsystem.getDirectory("dem"),
                AppData.getSharedPrefsFile(context, "${context.packageName}_widget_preferences"),
                if (!preferences.backup.includeMapsforgeMaps) {
                    fileSubsystem.getDirectory(OFFLINE_MAPS_DIRECTORY)
                } else {
                    null
                }
            ).filterNotNull()

            val output = fileSubsystem.output(destination) ?: return false
            output.use {
                ZipUtils.zip(it, *filesToBackup.toTypedArray(), excludedFiles = excludedFiles)
            }
            return true
        } finally {
            appVersionFile.delete()
        }
    }

    /**
     * Restores the app data from the given source zip file
     * @param source the source file - must be a zip file
     */
    suspend fun restore(source: Uri, onProgress: ((Float) -> Unit)? = null): Unit = onIO {
        backupLock.withLock { restoreBackup(source, onProgress) }
    }

    private suspend fun restoreBackup(source: Uri, onProgress: ((Float) -> Unit)?) {
        val available = availableBytes()
        val limits = ZipLimits(maxBytes = available - available / 10)
        val backup = verifyBackupFile(source, limits)

        val root = AppData.getDataDirectory(context)
        val workspace = File(context.cacheDir, "restore-${java.util.UUID.randomUUID()}")
        val staged = File(workspace, "staged")
        val previous = File(workspace, "previous")
        try {
            FileMoves(workspace).use { moves ->
                if (!staged.mkdirs() || !previous.mkdir()) throw IOException("Cannot stage backup")
                val entries = extractBackup(source, staged, limits, backup, onProgress)
                TrailSenseServiceUtils.stopServices(context)
                AppDatabase.close()
                moves.commit {
                    for (entry in entries) {
                        moves.install(entry, File(root, entry.name), previous, merge = entry.name != "shared_prefs")
                    }
                }
            }
        } catch (e: IOException) {
            throw InvalidBackupException(e)
        }

        deleteVersionFiles()
        CacheFileSystem(context).delete(CachedTileRepo.TILES_FOLDER, true)
        onProgress?.invoke(1f)
    }

    private suspend fun extractBackup(
        source: Uri,
        staged: File,
        limits: ZipLimits,
        backup: BackupMetadata,
        onProgress: ((Float) -> Unit)?
    ): Array<File> {
        val stream = fileSubsystem.stream(source) ?: throw InvalidBackupException()
        var count = 0
        stream.use {
            ZipUtils.unzip(it, staged, limits) {
                count++
                onProgress?.invoke(0.9f * count / backup.fileCount.coerceAtLeast(1))
            }
        }
        renameSharedPrefsFile(File(staged, "shared_prefs"), backup.sharedPrefsFileName)
        return validatedEntries(staged, backup)
    }

    private fun validatedEntries(staged: File, backup: BackupMetadata): Array<File> {
        val entries = staged.listFiles().orEmpty()
            .filterNot { it.isFile && it.name.startsWith("app-version-") }
            .toTypedArray()
        val allowed = setOf("files", "databases", "shared_prefs")
        if (entries.any { !it.isDirectory || it.name !in allowed }) throw InvalidBackupException()
        val hasDatabase = File(staged, "databases").listFiles().orEmpty().any {
            it.isFile && it.name.startsWith("trail_sense")
        }
        if (backup.sharedPrefsFileName == null && !hasDatabase) throw InvalidBackupException()
        return entries
    }

    private fun deleteVersionFiles() {
        fileSubsystem.list("")
            .filter { it.name.startsWith("app-version-") }
            .forEach { it.delete() }
    }

    private fun renameSharedPrefsFile(directory: File, name: String?) {
        if (name == null) return
        val source = File(directory, name)
        val target = File(directory, "${context.packageName}_preferences.xml")
        if (!source.isFile || (source != target && !source.renameTo(target))) {
            throw InvalidBackupException()
        }
    }

    private suspend fun verifyBackupFile(backupUri: Uri, limits: ZipLimits): BackupMetadata = onIO {
        val files = try {
            fileSubsystem.stream(backupUri)?.use {
                ZipUtils.list(it, limits)
            }
        } catch (e: IOException) {
            throw InvalidBackupException(e)
        } ?: throw InvalidBackupException()

        val appVersionFile =
            files.firstOrNull { (file, _) -> file.path.contains("app-version") }
        val version = appVersionFile?.let { extractVersionCode(it.file.path) }
        if (version == null) {
            throw InvalidBackupException()
        }
        if (version > Package.getVersionCode(context)) {
            throw NewerBackupException()
        }

        val pathsToLookFor = listOf(
            Regex("databases/trail_sense.*"),
            Regex("shared_prefs/com\\.kylecorry\\.trail_sense.*_preferences.xml"),
        )
        if (files.none { (file, _) -> pathsToLookFor.any { re -> re.matches(file.path) } }) {
            throw InvalidBackupException()
        }

        BackupMetadata(files.size, getSharedPrefsFileName(files))
    }

    private fun getSharedPrefsFileName(files: List<ZipFile>): String? {
        return files.firstOrNull { (file, isDirectory) ->
            !isDirectory &&
                    !file.name.contains("widget_preferences") &&
                    SHARED_PREFS_REGEX.matches(file.path)
        }?.file?.name
    }

    private fun getFilesToBackup(): List<File> {
        val files = AppData.getFilesDirectory(context)
        val database = AppData.getDatabaseDirectory(
            context,
            "trail_sense"
        )
        val sharedPrefsDir = AppData.getSharedPrefsDirectory(context)
        return listOfNotNull(database, sharedPrefsDir, files)
    }

    private fun extractVersionCode(path: String): Long? {
        val regex = Regex("app-version-(\\d+).txt")
        val match = regex.find(path) ?: return null
        return match.groupValues[1].toLongOrNull()
    }

    class InvalidBackupException(cause: Throwable? = null) : Exception(cause)
    class NewerBackupException : Exception()

    private data class BackupMetadata(
        val fileCount: Int,
        val sharedPrefsFileName: String?
    )

    companion object {
        private val backupLock = Mutex()
        private const val OFFLINE_MAPS_DIRECTORY = "offline_maps"
        private val SHARED_PREFS_REGEX =
            Regex("shared_prefs/com\\.kylecorry\\.trail_sense.*_preferences.xml")
    }

}

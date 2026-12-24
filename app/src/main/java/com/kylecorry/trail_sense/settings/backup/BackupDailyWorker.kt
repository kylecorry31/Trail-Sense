package com.kylecorry.trail_sense.settings.backup

import android.content.Context
import android.os.SystemClock
import androidx.work.WorkerParameters
import com.kylecorry.andromeda.background.DailyWorker
import com.kylecorry.andromeda.background.IOneTimeTaskScheduler
import com.kylecorry.andromeda.background.OneTimeTaskSchedulerFactory
import com.kylecorry.andromeda.files.ContentDocument
import com.kylecorry.andromeda.files.ContentFileSystem
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.logging.Logger
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalTime

class BackupDailyWorker(context: Context, params: WorkerParameters) : DailyWorker(
    context,
    params,
    wakelockDuration = Duration.ofMinutes(1),
    tolerance = Duration.ofHours(6),
    getPreferences = { PreferencesSubsystem.getInstance(context).preferences },
) {

    override fun isEnabled(context: Context): Boolean {
        val prefs = UserPreferences(context)
        return prefs.backup.isAutoBackupEnabled
    }

    override fun getScheduledTime(context: Context): LocalTime {
        return LocalTime.of(22, 0)
    }

    @Suppress("TooGenericExceptionCaught")
    override suspend fun execute(context: Context) {
        val prefs = UserPreferences(context)
        val logger = getAppService<Logger>()
        val uri = prefs.backup.autoBackupUri
        if (uri == null) {
            logger.warn(TAG, "Automatic backup is enabled but no directory is set")
            return
        }
        val contentFileSystem = ContentFileSystem(context, uri)
        val failedAlerter = BackupFailedAlerter(context)

        val start = SystemClock.elapsedRealtime()
        try {
            createBackup(context, contentFileSystem)
        } catch (e: Exception) {
            if (e !is CancellationException) {
                logger.error(TAG, "Automatic backup failed", e)
                failedAlerter.alert()
            }
            throw e
        }
        failedAlerter.dismiss()

        val allFiles = contentFileSystem.listFiles()
        val filesToDelete = allFiles
            .filter { it.name?.matches(Regex("trail-sense-\\d+.zip")) == true }
            .sortedByDescending { it.lastModified() }
            .drop(prefs.backup.autoBackupCount)

        filesToDelete.forEach {
            contentFileSystem.deleteFile(it.name ?: "")
        }

        logger.info(
            TAG,
            "Automatic backup created in ${SystemClock.elapsedRealtime() - start}ms, deleted ${filesToDelete.size} old backups"
        )
    }

    private suspend fun createBackup(context: Context, contentFileSystem: ContentFileSystem) {
        val fileName = "trail-sense-${Instant.now().epochSecond}.zip"
        val destination = createBackupFile(contentFileSystem, fileName)

        var isComplete = false
        try {
            isComplete = BackupService(context).backup(destination.uri)
            if (!isComplete) {
                throw IOException("Unable to open the automatic backup file")
            }
        } finally {
            if (!isComplete) {
                contentFileSystem.deleteFile(destination.displayName ?: fileName)
            }
        }
    }

    private fun createBackupFile(
        contentFileSystem: ContentFileSystem,
        fileName: String
    ): ContentDocument {
        if (!contentFileSystem.canWrite()) {
            throw IOException("Unable to write to the automatic backup directory")
        }
        return contentFileSystem.createFile(fileName, "application/zip")
            ?: throw IOException("Unable to create the automatic backup file")
    }

    override val uniqueId: Int = UNIQUE_ID


    companion object {

        const val UNIQUE_ID = 21739812
        private const val TAG = "BackupDailyWorker"

        private fun getScheduler(context: Context): IOneTimeTaskScheduler {
            return OneTimeTaskSchedulerFactory(context).deferrable(
                BackupDailyWorker::class.java,
                UNIQUE_ID
            )
        }

        fun start(context: Context) {
            getScheduler(context).start()
        }

        fun stop(context: Context) {
            getScheduler(context).cancel()
        }
    }
}

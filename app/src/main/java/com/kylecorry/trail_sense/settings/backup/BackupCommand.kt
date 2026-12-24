package com.kylecorry.trail_sense.settings.backup

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.alerts.CoroutineAlerts
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.commands.CoroutineCommand
import com.kylecorry.trail_sense.shared.io.UriPicker
import com.kylecorry.trail_sense.shared.logging.Logger
import kotlinx.coroutines.CancellationException
import java.time.Instant

class BackupCommand(private val context: Context, private val uriPicker: UriPicker) :
    CoroutineCommand {

    private val backupService = BackupService(context)

    override suspend fun execute() {
        val isCancelled = CoroutineAlerts.dialog(
            context,
            context.getString(R.string.backup),
            context.getString(R.string.backup_disclaimer),
            okText = context.getString(R.string.backup)
        )

        if (isCancelled) return

        val destination = uriPicker.create(
            "trail-sense-${Instant.now().epochSecond}.zip",
            "application/zip"
        ) ?: return

        val isSuccessful = Alerts.withLoading(
            context,
            context.getString(R.string.backing_up_loading_message)
        ) {
            createBackup(destination)
        }

        val message = if (isSuccessful) R.string.done else R.string.backup_failed
        Alerts.toast(context, context.getString(message))
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun createBackup(destination: Uri): Boolean = onIO {
        val document = DocumentFile.fromSingleUri(context, destination)
        val isNewDocument = document?.length() == 0L
        val isSuccessful = try {
            backupService.backup(destination)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            getAppService<Logger>().error(TAG, "Backup failed", e)
            false
        }

        if (!isSuccessful && isNewDocument) {
            document.delete()
        }

        isSuccessful
    }

    companion object {
        private const val TAG = "BackupCommand"
    }
}

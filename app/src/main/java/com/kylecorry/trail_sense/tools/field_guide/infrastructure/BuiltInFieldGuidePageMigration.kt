package com.kylecorry.trail_sense.tools.field_guide.infrastructure

import android.content.Context
import androidx.room.withTransaction
import com.kylecorry.andromeda.files.FileSaver
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.main.persistence.AppDatabase
import com.kylecorry.trail_sense.shared.io.FileSubsystem
import com.kylecorry.trail_sense.shared.logging.Logger
import java.io.IOException
import java.util.UUID

class BuiltInFieldGuidePageMigration(private val context: Context) {

    private val database = AppDatabase.getInstance(context)
    private val pageDao = database.fieldGuidePageDao()
    private val sightingDao = database.fieldGuideSightingDao()
    private val files = FileSubsystem.getInstance(context)

    @Suppress("TooGenericExceptionCaught")
    suspend fun migrate() = onIO {
        sightingDao.getBuiltInPageIds().forEach {
            // WHY: A failed page is retried on the next read, so it must not block the user's pages
            try {
                migratePage(it)
            } catch (e: Exception) {
                getAppService<Logger>().error(TAG, "Unable to migrate built-in field guide page $it", e)
            }
        }
    }

    private suspend fun migratePage(builtInPageId: Long) {
        val page = BuiltInFieldGuide.getFieldGuidePage(context, builtInPageId)
        if (page == null) {
            getAppService<Logger>().warn(TAG, "Deleting sightings of unknown built-in field guide page $builtInPageId")
            sightingDao.deleteAllSightingsForPage(builtInPageId)
            return
        }

        val images = page.images.map { copyAssetImage(it) }
        if (images.any { it == null }) {
            images.filterNotNull().forEach { files.delete(it) }
            return
        }

        val entity = FieldGuidePageEntity.fromFieldGuidePage(page.copy(id = 0, images = images.filterNotNull()))
        database.withTransaction {
            val newPageId = pageDao.upsert(entity)
            sightingDao.moveSightings(builtInPageId, newPageId)
        }
    }

    private suspend fun copyAssetImage(path: String): String? {
        val assetPath = path.removePrefix(FileSubsystem.SCHEME_ASSETS)
        val localPath = "field_guide/${UUID.randomUUID()}.webp"
        return try {
            val stream = files.streamAsset(assetPath) ?: return null
            stream.use { FileSaver().save(it, files.get(localPath, create = true)) }
            localPath
        } catch (e: IOException) {
            getAppService<Logger>().error(TAG, "Unable to copy field guide image $assetPath", e)
            files.delete(localPath)
            null
        }
    }

    companion object {
        private const val TAG = "BuiltInFieldGuidePageMigration"
    }
}

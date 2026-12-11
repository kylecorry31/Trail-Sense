package com.kylecorry.trail_sense.tools.field_guide.infrastructure

import android.content.Context
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.kylecorry.andromeda.background.IOneTimeTaskScheduler
import com.kylecorry.andromeda.background.WorkTaskScheduler

class BuiltInFieldGuidePageMigrationWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        FieldGuideRepo.getInstance(applicationContext).migrateBuiltInPages()
        return Result.success()
    }

    companion object {
        private const val UNIQUE_ID = 72915364

        private fun getScheduler(context: Context): IOneTimeTaskScheduler {
            return WorkTaskScheduler(
                context.applicationContext,
                BuiltInFieldGuidePageMigrationWorker::class.java,
                WorkTaskScheduler.createStringId(context, UNIQUE_ID),
                // WHY: Below Android 12, expedited work needs a foreground notification, which isn't worth it here
                expedited = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            )
        }

        fun start(context: Context) {
            getScheduler(context).start()
        }
    }
}

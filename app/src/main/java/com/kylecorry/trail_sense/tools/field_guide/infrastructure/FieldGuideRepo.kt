package com.kylecorry.trail_sense.tools.field_guide.infrastructure

import android.annotation.SuppressLint
import android.content.Context
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.trail_sense.main.persistence.AppDatabase
import com.kylecorry.trail_sense.shared.getUpsertedId
import com.kylecorry.trail_sense.shared.io.FileSubsystem
import com.kylecorry.trail_sense.tools.field_guide.domain.FieldGuidePage
import com.kylecorry.trail_sense.tools.field_guide.domain.Sighting
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant

class FieldGuideRepo private constructor(context: Context) : IFieldGuideRepo {

    private val pageDao = AppDatabase.getInstance(context).fieldGuidePageDao()
    private val sightingDao = AppDatabase.getInstance(context).fieldGuideSightingDao()
    private val files = FileSubsystem.getInstance(context)

    private val builtInPageMigration = BuiltInFieldGuidePageMigration(context)
    private val migrationLock = Mutex()

    override suspend fun getAllPages(): List<FieldGuidePage> = onIO {
        migrateBuiltInPages()
        val sightings = sightingDao.getAllSightings().map { it.toSighting() }.groupBy { it.fieldGuidePageId }
        pageDao.getAllPages().map {
            it.toFieldGuidePage().copy(sightings = sightings[it.id] ?: emptyList())
        }
    }

    override suspend fun getMapPages(bounds: CoordinateBounds): List<FieldGuidePage> = onIO {
        migrateBuiltInPages()
        val sightings = sightingDao.getMapSightings(bounds.north, bounds.east, bounds.south, bounds.west)
            .map { it.toSighting() }
            .groupBy { it.fieldGuidePageId }
        // WHY: SQLite allows at most 999 query parameters before Android 12
        sightings.keys.chunked(500).flatMap { pageDao.getPages(it) }.map {
            it.toFieldGuidePage().copy(sightings = sightings[it.id] ?: emptyList())
        }
    }

    override suspend fun getPage(id: Long): FieldGuidePage? = onIO {
        migrateBuiltInPages()
        val page = pageDao.getPage(id)?.toFieldGuidePage()
        val sightings = sightingDao.getSightingsForPage(id).map { it.toSighting() }
        page?.copy(sightings = sightings)
    }

    override suspend fun delete(page: FieldGuidePage) = onIO {
        page.images.forEach { files.delete(it) }
        sightingDao.deleteAllSightingsForPage(page.id)
        pageDao.delete(FieldGuidePageEntity.fromFieldGuidePage(page))
    }

    override suspend fun add(page: FieldGuidePage): Long = onIO {
        if (page.id != 0L) {
            val existing = pageDao.getPage(page.id)?.toFieldGuidePage()
            existing?.images?.filter { it !in page.images }?.forEach { files.delete(it) }
        }

        val entity = FieldGuidePageEntity.fromFieldGuidePage(page)
        pageDao.upsert(entity).getUpsertedId(page.id)
    }

    override suspend fun addSighting(sighting: Sighting): Long = onIO {
        val entity = FieldGuideSightingEntity.fromSighting(sighting.copy(updatedOn = Instant.now()))
        sightingDao.upsert(entity).getUpsertedId(sighting.id)
    }

    override suspend fun getSighting(id: Long): Sighting? = onIO {
        sightingDao.getSighting(id)?.toSighting()
    }

    override suspend fun deleteSighting(sighting: Sighting) = onIO {
        sightingDao.delete(FieldGuideSightingEntity.fromSighting(sighting))
    }

    suspend fun migrateBuiltInPages() {
        migrationLock.withLock {
            builtInPageMigration.migrate()
        }
    }

    companion object {
        @SuppressLint("StaticFieldLeak")
        private var instance: FieldGuideRepo? = null

        @Synchronized
        fun getInstance(context: Context): FieldGuideRepo {
            if (instance == null) {
                instance = FieldGuideRepo(context.applicationContext)
            }
            return instance!!
        }
    }
}

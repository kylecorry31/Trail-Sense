package com.kylecorry.trail_sense.tools.tides.infrastructure.persistence

import android.annotation.SuppressLint
import android.content.Context
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.persistence.AppDatabase
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import com.kylecorry.trail_sense.tools.tides.domain.TideEstimator

class TideSourceRepo private constructor(
    private val dao: TideSourceDao,
    private val context: Context
) {

    suspend fun getTideSources(visibleIn: CoordinateBounds? = null): List<TideSource> = onIO {
        val sourceEntities = dao.getTideSources()
        val sources = mutableListOf<TideSource>()

        for (entity in sourceEntities) {
            if (visibleIn != null && !entity.isVisibleIn(visibleIn)) continue
            val rows = dao.getTideSourceRows(entity.id).map { it.toTide() }.sortedBy { it.time }
            sources.add(entity.toTideSource(rows))
        }

        listOf(
            TideSource(
                -1,
                emptyList(),
                context.getString(R.string.navigation_nearby_category),
                isEditable = false,
                estimator = TideEstimator.Model()
            )
        ) + sources
    }

    private fun TideSourceEntity.isVisibleIn(bounds: CoordinateBounds): Boolean {
        if (!isVisible || latitude == null || longitude == null) return false
        return bounds.contains(Coordinate(latitude, longitude))
    }

    suspend fun getTideSource(id: Long): TideSource? {
        val rows = dao.getTideSourceRows(id).map { it.toTide() }.sortedBy { it.time }
        return dao.getTideSource(id)?.toTideSource(rows)
    }

    suspend fun addTideSource(source: TideSource): Long {
        return if (source.id == 0L) {
            val newId = dao.insert(TideSourceEntity.from(source))
            addTides(newId, source.tides)
            newId
        } else {
            deleteTides(source.id)
            addTides(source.id, source.tides)
            dao.update(TideSourceEntity.from(source))
            source.id
        }
    }

    suspend fun deleteTideSource(source: TideSource) {
        deleteTides(source.id)
        dao.delete(TideSourceEntity.from(source))
    }

    suspend fun addTides(sourceId: Long, tides: List<Tide>) {
        dao.bulkInsert(tides.map { TideSourceRowEntity.from(0, sourceId, it) })
    }

    suspend fun deleteTides(sourceId: Long) {
        dao.deleteRowsForSource(sourceId)
    }

    companion object {
        @SuppressLint("StaticFieldLeak")
        private var instance: TideSourceRepo? = null

        @Synchronized
        fun getInstance(context: Context): TideSourceRepo {
            if (instance == null) {
                instance = TideSourceRepo(
                    AppDatabase.getInstance(context).tideSourceDao(),
                    context.applicationContext
                )
            }
            return instance!!
        }
    }

}

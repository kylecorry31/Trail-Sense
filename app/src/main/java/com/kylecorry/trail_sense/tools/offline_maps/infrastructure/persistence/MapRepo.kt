package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.persistence

import android.annotation.SuppressLint
import android.content.Context
import android.util.Size
import androidx.core.net.toUri
import com.kylecorry.andromeda.core.math.MathUtils
import com.kylecorry.andromeda.core.tryOrNothing
import com.kylecorry.luna.concurrency.ParallelCoroutineRunner
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.trail_sense.main.persistence.AppDatabase
import com.kylecorry.trail_sense.shared.events.EventData
import com.kylecorry.trail_sense.shared.getUpsertedId
import com.kylecorry.trail_sense.shared.io.FileSubsystem
import com.kylecorry.trail_sense.tools.offline_maps.OfflineMapsToolRegistration
import com.kylecorry.trail_sense.tools.offline_maps.domain.OfflineMap
import com.kylecorry.trail_sense.tools.offline_maps.domain.OfflineMapFile
import com.kylecorry.trail_sense.tools.offline_maps.domain.OfflineMapType
import com.kylecorry.trail_sense.tools.offline_maps.domain.groups.MapGroup
import com.kylecorry.trail_sense.tools.offline_maps.domain.isExternal
import com.kylecorry.trail_sense.tools.offline_maps.domain.photo_maps.PhotoMap
import com.kylecorry.trail_sense.tools.offline_maps.infrastructure.photo_maps.persistence.PhotoMapEntity
import com.kylecorry.trail_sense.tools.offline_maps.domain.trail_maps.TrailMap
import com.kylecorry.trail_sense.tools.offline_maps.infrastructure.groups.MapGroupEntity
import com.kylecorry.trail_sense.tools.offline_maps.infrastructure.trail_maps.mapsforge.MapsforgeAdapter
import com.kylecorry.trail_sense.tools.offline_maps.infrastructure.trail_maps.persistence.TrailMapEntity
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolEventEmitter
import java.util.UUID

class MapRepo private constructor(context: Context) {
    private val offlineMapFileDao = AppDatabase.getInstance(context).trailMapDao()
    private val photoMapDao = AppDatabase.getInstance(context).photoMapDao()
    private val mapGroupDao = AppDatabase.getInstance(context).mapGroupDao()
    private val files = FileSubsystem.getInstance(context)

    suspend fun getPhotoMaps(): List<PhotoMap> = onIO {
        val photoMaps = photoMapDao.getAll()
        val runner = ParallelCoroutineRunner(MAX_PARALLEL)
        runner.map(photoMaps, ::convertToMap)
    }

    suspend fun getTrailMaps(): List<TrailMap> = onIO {
        offlineMapFileDao.getAllSync().map { convertToMap(it) }
    }

    suspend fun getMapGroup(id: Long): MapGroup? = onIO {
        mapGroupDao.get(id)?.toMapGroup()
    }

    suspend fun getPhotoMap(id: Long): PhotoMap? = onIO {
        photoMapDao.get(id)?.let { convertToMap(it) }
    }

    suspend fun getTrailMap(id: Long): TrailMap? = onIO {
        offlineMapFileDao.get(id)?.let { convertToMap(it) }
    }

    suspend fun delete(map: PhotoMap) = onIO {
        map.files.forEach {
            tryOrNothing { files.delete(it.path) }
        }
        photoMapDao.delete(PhotoMapEntity.from(map))
        emit(OfflineMapsToolRegistration.BROADCAST_OFFLINE_MAP_DELETED, map.id, OfflineMapType.Photo)
    }

    suspend fun delete(map: TrailMap) = onIO {
        if (map.isExternal()) {
            releaseExternalAccessIfUnused(map)
        } else {
            map.files.forEach {
                tryOrNothing { files.delete(it.path) }
            }
        }
        offlineMapFileDao.delete(TrailMapEntity.from(map))
        emit(OfflineMapsToolRegistration.BROADCAST_OFFLINE_MAP_DELETED, map.id, OfflineMapType.Trail)
    }

    suspend fun copyToAppStorage(map: TrailMap): TrailMap? = onIO {
        if (!map.isExternal()) {
            return@onIO map
        }

        val saved = files.copyToLocal(
            map.mapFile.path.toUri(),
            OFFLINE_MAPS_DIRECTORY,
            "${UUID.randomUUID()}.${MapsforgeAdapter.MAPSFORGE_MAP_EXTENSION}"
        ) ?: return@onIO null

        val updated = map.copy(
            files = listOf(
                OfflineMapFile(files.getLocalPath(saved), saved.length(), TrailMap.FILE_ROLE_MAPSFORGE_MAP)
            )
        )
        add(updated)
        releaseExternalAccessIfUnused(map)
        updated
    }

    private suspend fun releaseExternalAccessIfUnused(map: TrailMap) = onIO {
        val otherMaps = offlineMapFileDao.getAllSync().filter { it.id != map.id }
        for (file in map.files) {
            if (otherMaps.none { it.path == file.path }) {
                files.releasePersistentAccess(file.path.toUri())
            }
        }
    }

    suspend fun delete(group: MapGroup) {
        mapGroupDao.delete(MapGroupEntity.from(group))
    }

    suspend fun add(group: MapGroup): Long = onIO {
        if (group.id != 0L) {
            mapGroupDao.update(MapGroupEntity.from(group))
            group.id
        } else {
            mapGroupDao.insert(MapGroupEntity.from(group))
        }
    }

    suspend fun add(map: PhotoMap): Long = onIO {
        val newId = photoMapDao.upsert(PhotoMapEntity.from(map)).getUpsertedId(map.id)
        emit(
            if (map.id == 0L) OfflineMapsToolRegistration.BROADCAST_OFFLINE_MAP_ADDED else OfflineMapsToolRegistration.BROADCAST_OFFLINE_MAP_CHANGED,
            newId,
            OfflineMapType.Photo
        )
        newId
    }

    suspend fun add(file: TrailMap): Long = onIO {
        val newId = offlineMapFileDao.upsert(TrailMapEntity.from(file)).getUpsertedId(file.id)
        emit(
            if (file.id == 0L) OfflineMapsToolRegistration.BROADCAST_OFFLINE_MAP_ADDED else OfflineMapsToolRegistration.BROADCAST_OFFLINE_MAP_CHANGED,
            newId,
            OfflineMapType.Trail
        )
        newId
    }

    suspend fun getPhotoMaps(parentId: Long?): List<PhotoMap> = onIO {
        val maps = photoMapDao.getAllWithParent(parentId)
        val runner = ParallelCoroutineRunner(MAX_PARALLEL)
        runner.map(maps, ::convertToMap)
    }

    suspend fun getTrailMaps(parentId: Long?): List<TrailMap> = onIO {
        offlineMapFileDao.getAllWithParent(parentId).map { convertToMap(it) }
    }

    suspend fun getMapGroups(parentId: Long?): List<MapGroup> = onIO {
        mapGroupDao.getAllWithParent(parentId).map { it.toMapGroup() }
    }

    suspend fun searchMaps(nameFilter: String, parentId: Long?): List<OfflineMap> = onIO {
        val photoMaps = photoMapDao.getAllNested(parentId).filter { it.name.contains(nameFilter, ignoreCase = true) }
        val trailMaps = offlineMapFileDao.getAllNested(parentId).filter { it.name.contains(nameFilter, ignoreCase = true) }
        val runner = ParallelCoroutineRunner(MAX_PARALLEL)
        runner.map(photoMaps, ::convertToMap) + trailMaps.map { convertToMap(it) }
    }

    /**
     * @return the creation time (epoch millis), or ID when unknown, of the maps nested in each child group
     */
    suspend fun getChildGroupCreationTimes(parentId: Long?): Map<Long, List<Long>> = onIO {
        mapGroupDao.getAllContents(parentId).groupBy({ it.groupId }, { it.createdOnOrId })
    }

    /**
     * @return the bounds, or null when not calibrated, of the maps nested in each child group
     */
    suspend fun getChildGroupBounds(parentId: Long?): Map<Long, List<CoordinateBounds?>> = onIO {
        val runner = ParallelCoroutineRunner(MAX_PARALLEL)
        val photoMaps = runner.map(photoMapDao.getAllInChildGroups(parentId)) {
            it.groupId to convertToMap(it.map).bounds
        }
        val trailMaps = offlineMapFileDao.getAllInChildGroups(parentId).map { it.groupId to it.toBounds() }
        (photoMaps + trailMaps).groupBy({ it.first }, { it.second })
    }

    private fun convertToMap(map: TrailMapEntity): TrailMap {
        val newMap = map.toTrailMap()
        return if (newMap.isExternal()) {
            newMap.copy(isAvailable = newMap.files.all { files.canRead(it.path) })
        } else {
            newMap
        }
    }

    private suspend fun getImageSize(map: PhotoMapEntity): Size {
        if (map.imageWidth != null && map.imageHeight != null) {
            return Size(map.imageWidth, map.imageHeight)
        }

        val size = files.imageSize(map.filename)
        if (size.width > 0 && size.height > 0) {
            photoMapDao.updateImageSize(map.id, size.width, size.height)
        }
        return size
    }

    private suspend fun convertToMap(map: PhotoMapEntity): PhotoMap {
        val newMap = map.toMap()
        val size = getImageSize(map)
        val pdfFilename = map.filename.replace(".webp", "") + ".pdf"
        val hasPdf = map.pdfHeight != null && map.pdfWidth != null && files.get(pdfFilename).exists()

        val pdfSize =
            if (hasPdf) {
                val scaledSize = MathUtils.scaleToBounds(
                    Size(map.pdfWidth, map.pdfHeight),
                    Size(PhotoMap.DESIRED_PDF_SIZE, PhotoMap.DESIRED_PDF_SIZE)
                )

                com.kylecorry.sol.math.geometry.Size(
                    scaledSize.width.toFloat(),
                    scaledSize.height.toFloat()
                )
            } else {
                null
            }

        return newMap.copy(
            files = listOfNotNull(
                OfflineMapFile(map.filename, files.size(map.filename), PhotoMap.FILE_ROLE_IMAGE),
                if (hasPdf) OfflineMapFile(pdfFilename, files.size(pdfFilename), PhotoMap.FILE_ROLE_PDF) else null
            ),
            georeference = newMap.georeference.copy(
                size = pdfSize ?: com.kylecorry.sol.math.geometry.Size(
                    size.width.toFloat(),
                    size.height.toFloat()
                ),
                imageSize = com.kylecorry.sol.math.geometry.Size(
                    size.width.toFloat(),
                    size.height.toFloat()
                )
            )
        )
    }

    private fun emit(broadcastId: String, mapId: Long, mapType: OfflineMapType) {
        val data = EventData().apply {
            putLong(OfflineMapsToolRegistration.BROADCAST_PARAM_OFFLINE_MAP_ID, mapId)
            putLong(OfflineMapsToolRegistration.BROADCAST_PARAM_OFFLINE_MAP_TYPE, mapType.id)
        }
        ToolEventEmitter.broadcast(broadcastId, data)
    }

    companion object {
        @SuppressLint("StaticFieldLeak")
        private var instance: MapRepo? = null

        private const val MAX_PARALLEL = 10
        private const val OFFLINE_MAPS_DIRECTORY = "offline_maps"

        @Synchronized
        fun getInstance(context: Context): MapRepo {
            if (instance == null) {
                instance = MapRepo(context.applicationContext)
            }
            return instance!!
        }
    }

}

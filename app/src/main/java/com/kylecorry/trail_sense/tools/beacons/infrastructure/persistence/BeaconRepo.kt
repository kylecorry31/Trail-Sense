package com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence

import android.content.Context
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.main.persistence.AppDatabase
import com.kylecorry.trail_sense.shared.io.FileSubsystem
import com.kylecorry.trail_sense.tools.beacons.BeaconsToolRegistration
import com.kylecorry.trail_sense.tools.beacons.domain.Beacon
import com.kylecorry.trail_sense.tools.beacons.domain.BeaconOwner
import com.kylecorry.trail_sense.tools.beacons.domain.BeaconSummary
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

class BeaconRepo private constructor(context: Context) {

    private val beaconDao = AppDatabase.getInstance(context).beaconDao()
    private val beaconGroupDao = AppDatabase.getInstance(context).beaconGroupDao()
    private val files = getAppService<FileSubsystem>()

    fun getBeacons(): Flow<List<Beacon>> = beaconDao.getAll()
        .map { it.map { it.toBeacon() } }
        .flowOn(Dispatchers.IO)

    suspend fun getBeaconsInGroup(groupId: Long?): List<BeaconEntity> =
        beaconDao.getAllInGroup(groupId)

    suspend fun getNestedBeacons(groupId: Long?): List<BeaconEntity> =
        beaconDao.getAllNested(groupId)

    suspend fun getChildGroupSummaries(groupId: Long?): Map<Long, List<BeaconSummary>> =
        beaconGroupDao.getAllContents(groupId).groupBy({ it.groupId }, { it.toSummary() })

    suspend fun getBeacon(id: Long): BeaconEntity? = beaconDao.get(id)

    suspend fun getTemporaryBeacon(owner: BeaconOwner): BeaconEntity? =
        beaconDao.getTemporaryBeacon(owner.id)

    suspend fun deleteBeacon(beacon: BeaconEntity) = onIO {
        val images = beaconDao.get(beacon.id)?.imagePaths ?: emptyList()
        beaconDao.delete(beacon)
        deleteImages(images)
        Tools.broadcast(BeaconsToolRegistration.BROADCAST_BEACONS_CHANGED)
    }

    suspend fun addBeacon(beacon: BeaconEntity): Long = onIO {
        val newId = if (beacon.id != 0L) {
            val previousImages = beaconDao.get(beacon.id)?.imagePaths ?: emptyList()
            beaconDao.update(beacon)
            deleteImages(previousImages - beacon.imagePaths.toSet())
            beacon.id
        } else {
            beaconDao.insert(beacon)
        }
        Tools.broadcast(BeaconsToolRegistration.BROADCAST_BEACONS_CHANGED)
        newId
    }

    suspend fun addBeaconGroup(group: BeaconGroupEntity): Long {
        return if (group.id != 0L) {
            beaconGroupDao.update(group)
            group.id
        } else {
            beaconGroupDao.insert(group)
        }
    }

    suspend fun deleteBeaconGroup(group: BeaconGroupEntity?) {
        val images = beaconDao.getAllInGroup(group?.id).flatMap { it.imagePaths }
        beaconDao.deleteInGroup(group?.id)
        deleteImages(images)
        Tools.broadcast(BeaconsToolRegistration.BROADCAST_BEACONS_CHANGED)

        val groups = getGroupsWithParent(group?.id)
        for (subGroup in groups) {
            deleteBeaconGroup(subGroup)
        }

        if (group != null) {
            beaconGroupDao.delete(group)
        }
    }

    private suspend fun deleteImages(images: List<String>) = onIO {
        images.forEach { files.delete(it) }
    }

    suspend fun getGroupsWithParent(parent: Long?): List<BeaconGroupEntity> =
        beaconGroupDao.getAllWithParent(parent)

    suspend fun getGroup(id: Long): BeaconGroupEntity? = beaconGroupDao.get(id)

    suspend fun getBeaconsInRegion(region: CoordinateBounds): List<BeaconEntity> {
        return if (region.east < region.west) {
            beaconDao.getAllInRegionNear180Meridian(
                region.north,
                region.south,
                region.east,
                region.west
            )
        } else {
            beaconDao.getAllInRegion(region.north, region.south, region.east, region.west)
        }
    }

    companion object {
        private var instance: BeaconRepo? = null

        @Synchronized
        fun getInstance(context: Context): BeaconRepo {
            if (instance == null) {
                instance = BeaconRepo(context.applicationContext)
            }
            return instance!!
        }
    }

}

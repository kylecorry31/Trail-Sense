package com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence

import android.content.Context
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.grouping.count.GroupCounter
import com.kylecorry.trail_sense.shared.grouping.filter.GroupFilter
import com.kylecorry.trail_sense.shared.grouping.persistence.GroupLoader
import com.kylecorry.trail_sense.tools.beacons.domain.Beacon
import com.kylecorry.trail_sense.tools.beacons.domain.BeaconGroup
import com.kylecorry.trail_sense.tools.beacons.domain.BeaconOwner
import com.kylecorry.trail_sense.tools.beacons.domain.IBeacon
import com.kylecorry.trail_sense.tools.navigation.infrastructure.Navigator

class BeaconService(context: Context) : IBeaconService {

    private val repo = BeaconRepo.getInstance(context)
    private val formatter by lazy { getAppService<FormatService>() }

    private val loaderWithoutCounts =
        GroupLoader(this::getGroupWithoutCount, this::getChildrenWithoutCounts)
    private val counter = GroupCounter(loaderWithoutCounts)
    override val loader = GroupLoader(this::getGroup, this::getChildren)
    private val filter = GroupFilter(loader)


    override suspend fun add(beacon: Beacon): Long {
        if (beacon.id == 0L && beacon.temporary) {
            val id = getTemporaryBeacon(beacon.owner)?.id ?: 0L
            return repo.addBeacon(BeaconEntity.from(beacon.copy(id = id)))
        }
        return repo.addBeacon(BeaconEntity.from(beacon))
    }

    override suspend fun add(group: BeaconGroup): Long {
        return repo.addBeaconGroup(BeaconGroupEntity.from(group))
    }


    override suspend fun getBeacons(
        groupId: Long?,
        includeGroups: Boolean,
        maxDepth: Int?,
        includeRoot: Boolean
    ): List<IBeacon> {
        return onIO {
            val root = listOfNotNull(
                if (includeRoot) {
                    loader.getGroup(groupId)
                } else {
                    null
                }
            )

            val beacons = root + loader.getChildren(groupId, maxDepth)
            if (includeGroups) {
                beacons
            } else {
                beacons.filterNot { it.isGroup }
            }
        }
    }

    private suspend fun getChildren(groupId: Long?): List<IBeacon> {
        return getChildrenWithoutCounts(groupId).map {
            if (it is BeaconGroup) it.copy(count = counter.count(it.id)) else it
        }
    }

    private suspend fun getChildrenWithoutCounts(groupId: Long?): List<IBeacon> {
        return repo.getBeaconsInGroup(groupId).map { it.toBeacon() } +
                repo.getGroupsWithParent(groupId).map { it.toBeaconGroup() }
    }

    override suspend fun getGroup(groupId: Long?): BeaconGroup? {
        return getGroupWithoutCount(groupId)?.copy(count = counter.count(groupId))
    }

    private suspend fun getGroupWithoutCount(groupId: Long?): BeaconGroup? {
        groupId ?: return null
        return repo.getGroup(groupId)?.toBeaconGroup()
    }

    override suspend fun getBeacon(beaconId: Long): Beacon? {
        return repo.getBeacon(beaconId)?.toBeacon()
    }

    override suspend fun getTemporaryBeacon(owner: BeaconOwner): Beacon? {
        return repo.getTemporaryBeacon(owner)?.toBeacon()
    }

    override suspend fun search(nameFilter: String, groupFilter: Long?): List<IBeacon> {
        return filter.filter(groupFilter) {
            val name = if (it is Beacon) formatter.formatBeaconName(it) else it.name
            name.contains(nameFilter, ignoreCase = true)
        }
    }

    override suspend fun getBeaconsInRegion(region: CoordinateBounds): List<Beacon> {
        return repo.getBeaconsInRegion(region).map { it.toBeacon() }
    }

    override suspend fun delete(group: BeaconGroup?) {
        repo.deleteBeaconGroup(group?.let { BeaconGroupEntity.from(it) })

        val navigator = DependencyRegistry.get<Navigator>()
        val destinationId = navigator.getBeaconDestinationId() ?: return
        if (repo.getBeacon(destinationId) == null) {
            navigator.cancelBeaconNavigation()
        }
    }

    override suspend fun delete(beacon: Beacon) {
        val navigator = DependencyRegistry.get<Navigator>()
        if (navigator.getBeaconDestinationId() == beacon.id) {
            navigator.cancelBeaconNavigation()
        }
        repo.deleteBeacon(BeaconEntity.from(beacon))
    }

}

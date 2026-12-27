package com.kylecorry.trail_sense.tools.beacons.infrastructure.loading

import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.grouping.lists.GroupedList
import com.kylecorry.trail_sense.shared.grouping.persistence.ISearchableGroupLoader
import com.kylecorry.trail_sense.tools.beacons.domain.Beacon
import com.kylecorry.trail_sense.tools.beacons.domain.BeaconOwner
import com.kylecorry.trail_sense.tools.beacons.domain.BeaconSummary
import com.kylecorry.trail_sense.tools.beacons.domain.IBeacon
import com.kylecorry.trail_sense.tools.beacons.infrastructure.IBeaconPreferences
import com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence.IBeaconService
import com.kylecorry.trail_sense.tools.beacons.infrastructure.sort.BeaconSortMethod
import com.kylecorry.trail_sense.tools.beacons.infrastructure.sort.NameBeaconSort

class BeaconLoader(
    private val beaconService: IBeaconService,
    private val prefs: IBeaconPreferences,
    private val sort: () -> BeaconSortMethod? = { null },
    private val location: () -> Coordinate = { Coordinate.zero }
) : ISearchableGroupLoader<IBeacon> {

    override suspend fun load(search: String?, group: Long?): List<IBeacon> = onIO {
        val beacons = if (search.isNullOrBlank()) {
            getBeaconsByGroup(group)
        } else {
            GroupedList(beaconService.search(search, group), emptyMap()) { BeaconSummary.from(it as Beacon) }
        }
        sortBeacons(beacons)
    }

    private suspend fun sortBeacons(beacons: GroupedList<IBeacon, BeaconSummary>): List<IBeacon> {
        return when (sort()) {
            BeaconSortMethod.MostRecent -> beacons.sortedByDescending { group -> group.maxOfOrNull { it.id } ?: 0L }
            BeaconSortMethod.Closest -> {
                val origin = location()
                beacons.sortedBy { group ->
                    group.minOfOrNull { it.coordinate.distanceTo(origin) } ?: Float.POSITIVE_INFINITY
                }
            }

            BeaconSortMethod.Name -> NameBeaconSort().sort(beacons.items)
            null -> beacons.items
        }
    }

    private suspend fun getBeaconsByGroup(group: Long?): GroupedList<IBeacon, BeaconSummary> {
        val beacons = beaconService.getBeaconList(group)
        val signal = if (group == null) getLastSignalBeacon() else null
        return if (signal == null) beacons else beacons + signal
    }

    private suspend fun getLastSignalBeacon(): Beacon? {
        return if (prefs.showLastSignalBeacon) {
            beaconService.getTemporaryBeacon(BeaconOwner.CellSignal)
        } else {
            null
        }
    }

    override suspend fun getGroup(id: Long): IBeacon? {
        return beaconService.getGroup(id)
    }
}

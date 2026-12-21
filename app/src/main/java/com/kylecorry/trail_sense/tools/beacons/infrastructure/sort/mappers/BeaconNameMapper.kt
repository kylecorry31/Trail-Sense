package com.kylecorry.trail_sense.tools.beacons.infrastructure.sort.mappers

import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.grouping.mapping.ISuspendMapper
import com.kylecorry.trail_sense.tools.beacons.domain.Beacon
import com.kylecorry.trail_sense.tools.beacons.domain.IBeacon

class BeaconNameMapper : ISuspendMapper<IBeacon, String> {
    private val formatter by lazy { getAppService<FormatService>() }

    override suspend fun map(item: IBeacon): String {
        return if (item is Beacon) formatter.formatBeaconName(item) else item.name
    }
}

package com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence

import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.tools.beacons.domain.BeaconSummary

data class GroupedBeaconEntity(
    val groupId: Long,
    val id: Long,
    val latitude: Double,
    val longitude: Double
) {
    fun toSummary(): BeaconSummary {
        return BeaconSummary(id, Coordinate(latitude, longitude))
    }
}

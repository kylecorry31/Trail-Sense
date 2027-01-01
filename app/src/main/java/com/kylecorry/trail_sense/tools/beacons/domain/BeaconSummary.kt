package com.kylecorry.trail_sense.tools.beacons.domain

import com.kylecorry.sol.units.Coordinate

data class BeaconSummary(val id: Long, val coordinate: Coordinate) {
    companion object {
        fun from(beacon: Beacon): BeaconSummary {
            return BeaconSummary(beacon.id, beacon.coordinate)
        }
    }
}

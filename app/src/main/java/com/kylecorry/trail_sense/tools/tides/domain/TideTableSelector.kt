package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance

object TideTableSelector {

    private val maxNearestDistance = Distance.kilometers(50f).meters().value

    /**
     * @param location the location to find the nearest table to, or null to skip choosing the nearest table
     */
    fun select(tables: List<TideTable>, preferredId: Long?, location: Coordinate?): TideTable? {
        return tables.firstOrNull { it.id == preferredId }
            ?: location?.let { getNearest(tables, it) }
            ?: tables.firstOrNull { it.isAutomaticNearbyTide }
    }

    private fun getNearest(tables: List<TideTable>, location: Coordinate): TideTable? {
        return tables
            .filter { it.location != null }
            .minByOrNull { it.location!!.distanceTo(location) }
            ?.takeIf { it.location!!.distanceTo(location) <= maxNearestDistance }
    }
}

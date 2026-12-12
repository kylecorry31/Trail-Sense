package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance

object TideSourceSelector {

    private val maxNearbyDistance = Distance.kilometers(50f).meters().value

    fun select(
        sources: List<TideSource>,
        lastId: Long?,
        useLast: Boolean,
        showNearest: Boolean,
        location: Coordinate
    ): TideSource? {
        val last = sources.firstOrNull { it.id == lastId }
        val preferred = last.takeIf { useLast }
        val nearest = if (showNearest || !useLast) getNearest(sources, location) else null
        return preferred
            ?: nearest
            ?: sources.firstOrNull { it.isAutomaticNearbyTide }
            ?: last
            ?: sources.firstOrNull()
    }

    private fun getNearest(sources: List<TideSource>, location: Coordinate): TideSource? {
        val (nearest, distance) = sources
            .mapNotNull { source -> source.location?.let { source to it.distanceTo(location) } }
            .minByOrNull { it.second }
            ?: return null

        if (distance <= maxNearbyDistance) {
            return nearest
        }

        return sources.firstOrNull { it.isAutomaticNearbyTide } ?: nearest
    }
}

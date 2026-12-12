package com.kylecorry.trail_sense.tools.tides.infrastructure.commands

import android.content.Context
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.sensors.LocationSubsystem
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import com.kylecorry.trail_sense.tools.tides.domain.TideSourceSelector
import com.kylecorry.trail_sense.tools.tides.infrastructure.TidePreferences
import com.kylecorry.trail_sense.tools.tides.infrastructure.persistence.TideSourceRepo

class LoadTideSourceCommand(private val context: Context) {

    suspend fun execute(useLast: Boolean = true, locationOverride: Coordinate? = null): TideSource? = onIO {
        val prefs = TidePreferences(context)
        val sources = TideSourceRepo.getInstance(context).getTideSources()
        val lastId = prefs.lastTide
        val showNearest = prefs.showNearestTide

        val isLastTideShownOnce = useLast && showNearest
        if (isLastTideShownOnce) {
            prefs.lastTide = null
        }

        val location = locationOverride ?: LocationSubsystem.getInstance(context).location
        TideSourceSelector.select(sources, lastId, useLast, showNearest, location)
    }

}

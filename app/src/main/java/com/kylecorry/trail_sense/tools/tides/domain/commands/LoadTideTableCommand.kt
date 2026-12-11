package com.kylecorry.trail_sense.tools.tides.domain.commands

import android.content.Context
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.trail_sense.shared.sensors.LocationSubsystem
import com.kylecorry.trail_sense.tools.tides.domain.TideTable
import com.kylecorry.trail_sense.tools.tides.domain.TideTableSelector
import com.kylecorry.trail_sense.tools.tides.infrastructure.TidePreferences
import com.kylecorry.trail_sense.tools.tides.infrastructure.persistence.TideTableRepo

class LoadTideTableCommand(private val context: Context) {

    suspend fun execute(): TideTable? = onIO {
        val prefs = TidePreferences(context)
        val lastTide = prefs.lastTide
        val location = if (prefs.showNearestTide) {
            prefs.lastTide = null
            LocationSubsystem.getInstance(context).location
        } else {
            null
        }
        TideTableSelector.select(
            TideTableRepo.getInstance(context).getTideTables(),
            lastTide,
            location
        )
    }

}

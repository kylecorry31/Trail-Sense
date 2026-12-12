package com.kylecorry.trail_sense.tools.tides.subsystem

import android.annotation.SuppressLint
import android.content.Context
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.sensors.LocationSubsystem
import com.kylecorry.trail_sense.tools.tides.domain.TideDetails
import com.kylecorry.trail_sense.tools.tides.domain.TideLocationKey
import com.kylecorry.trail_sense.tools.tides.infrastructure.TideService
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import com.kylecorry.trail_sense.tools.tides.infrastructure.commands.CurrentTideCommand
import com.kylecorry.trail_sense.tools.tides.infrastructure.commands.DailyTideCommand
import com.kylecorry.trail_sense.tools.tides.infrastructure.commands.LoadTideSourceCommand
import com.kylecorry.trail_sense.tools.tides.domain.TideEstimator
import com.kylecorry.trail_sense.tools.tides.domain.DailyTideData
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

class TidesSubsystem private constructor(private val context: Context) {

    private val tideService = TideService(context)
    private val loadTideSourceCommand = LoadTideSourceCommand(context)

    private var lastSource: TideSource? = null
    private var lastLocation: Coordinate? = null
    private var lastDate: LocalDate? = null
    private var lastDailyTide: DailyTideData? = null
    private val mutex = Mutex()

    suspend fun getNearestTide(location: Coordinate? = null): TideDetails? {
        val source = getTideSource(location) ?: return null
        // WHY: Automatic nearby tides resolve their location on the fly rather than storing it in the model
        val resolvedLocation = if (source.isAutomaticNearbyTide) {
            TideLocationKey.of(location ?: LocationSubsystem.getInstance(context).location)
        } else {
            null
        }
        val tide = CurrentTideCommand(tideService).execute(source)
        val times = mutex.withLock {
            if (isDailyStillValid(source, resolvedLocation)) {
                lastDailyTide!!
            } else {
                val newDaily = DailyTideCommand(tideService).execute(source, LocalDate.now())
                lastDailyTide = newDaily
                lastSource = source
                lastLocation = resolvedLocation
                lastDate = LocalDate.now()
                newDaily
            }
        }

        if (times.waterLevels.all { it.value == 0f }) {
            return null
        }

        return TideDetails(source, tide, times)
    }

    private suspend fun getTideSource(location: Coordinate?): TideSource? {
        val source = loadTideSourceCommand.execute(useLast = false, locationOverride = location) ?: return null

        if (source.isEditable || location == null) {
            return source
        }

        return TideSource(
            -1,
            emptyList(),
            isEditable = false,
            estimator = TideEstimator.Model(location)
        )
    }

    private fun isDailyStillValid(source: TideSource, location: Coordinate?): Boolean {
        if (lastDate == null || lastDailyTide == null) {
            return false
        }

        if (source != lastSource || location != lastLocation) {
            return false
        }

        return lastDate == LocalDate.now()
    }

    companion object {
        @SuppressLint("StaticFieldLeak")
        private var instance: TidesSubsystem? = null

        @Synchronized
        fun getInstance(context: Context): TidesSubsystem {
            if (instance == null) {
                instance = TidesSubsystem(context.applicationContext)
            }
            return instance!!
        }
    }

}

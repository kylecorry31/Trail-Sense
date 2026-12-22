package com.kylecorry.trail_sense.tools.navigation.infrastructure

import com.kylecorry.sol.units.CompassDirection
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.shared.DistanceUtils.toRelativeDistance
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.Units
import com.kylecorry.trail_sense.shared.UserPreferences
import java.time.Duration
import java.time.ZonedDateTime

class NavigationFormatter(
    private val formatter: FormatService,
    private val prefs: UserPreferences
) {

    fun formatBearing(degrees: Float): String {
        return formatter.formatDegrees(degrees, replace360 = true) + " " +
                formatter.formatDirection(CompassDirection.nearest(degrees))
    }

    fun formatDistance(distance: Distance): String {
        val relative = distance.convertTo(prefs.baseDistanceUnits).toRelativeDistance()
        val decimalPlaces = if (relative.value >= LARGE_DISTANCE_THRESHOLD) {
            0
        } else {
            Units.getDecimalPlaces(relative.units)
        }
        return formatter.formatDistance(relative, decimalPlaces, false)
    }

    fun formatDuration(duration: Duration): String {
        return formatter.formatDuration(duration, duration.toHours() >= LONG_DURATION_HOURS)
    }

    fun formatArrival(duration: Duration): String {
        return formatter.formatTime(ZonedDateTime.now().plus(duration), includeSeconds = false)
    }

    private companion object {
        const val LARGE_DISTANCE_THRESHOLD = 100f
        const val LONG_DURATION_HOURS = 100L
    }
}

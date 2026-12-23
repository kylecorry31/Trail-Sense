package com.kylecorry.trail_sense.tools.navigation.infrastructure

import android.content.Context
import com.kylecorry.sol.units.CompassDirection
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.DistanceUtils.toRelativeDistance
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.Units
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.tools.navigation.domain.Destination
import com.kylecorry.trail_sense.tools.navigation.domain.guidance.Guidance
import java.time.Duration
import java.time.ZonedDateTime

class NavigationFormatter(
    private val context: Context,
    private val formatter: FormatService,
    private val prefs: UserPreferences
) {

    fun formatName(destination: Destination): String {
        return when (destination) {
            is Destination.Beacon -> formatter.formatBeaconName(destination.beacon)
            is Destination.Path -> destination.path.name ?: context.getString(R.string.path)
            is Destination.Bearing -> context.getString(R.string.bearing)
        }
    }

    fun formatOffRouteDistance(guidance: Guidance): String? {
        return guidance.offRouteDistance?.let {
            context.getString(R.string.distance_away_from_self, formatDistance(it))
        }
    }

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

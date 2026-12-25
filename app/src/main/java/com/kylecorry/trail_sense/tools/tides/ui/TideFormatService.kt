package com.kylecorry.trail_sense.tools.tides.ui

import android.content.Context
import androidx.annotation.DrawableRes
import com.kylecorry.andromeda.core.math.DecimalFormatter
import com.kylecorry.sol.math.MathExtensions.roundPlaces
import com.kylecorry.sol.science.oceanography.TideType
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.tools.tides.domain.TideSource

class TideFormatService(private val context: Context) {

    private val formatter by lazy { FormatService.getInstance(context) }
    private val prefs by lazy { UserPreferences(context) }

    fun formatSourceName(source: TideSource): String {
        val location = source.location
        return source.name
            ?: if (location != null) formatter.formatLocation(location) else context.getString(
                android.R.string.untitled
            )
    }

    fun formatTideType(type: TideType?): String {
        return when (type) {
            TideType.High -> context.getString(R.string.high_tide)
            TideType.Low -> context.getString(R.string.low_tide)
            null -> context.getString(R.string.half_tide)
        }
    }

    fun formatHeight(meters: Float): String {
        return formatter.formatDistance(Distance.meters(meters).convertTo(prefs.baseDistanceUnits), 2, true)
    }

    /**
     * Formats a height to the precision of the tide predictions
     */
    fun formatShortHeight(meters: Float, includeUnits: Boolean = true): String {
        val height = Distance.meters(meters).convertTo(prefs.baseDistanceUnits)
        val decimalPlaces = if (height.units.isMetric) 2 else 1
        // WHY: Adding 0 removes the sign of a negative 0
        val rounded = height.value.roundPlaces(decimalPlaces) + 0f
        return if (includeUnits) {
            formatter.formatDistance(Distance.from(rounded, height.units), decimalPlaces, true)
        } else {
            DecimalFormatter.format(rounded, decimalPlaces)
        }
    }

    @DrawableRes
    fun getTideTypeImage(type: TideType?): Int {
        return when (type) {
            TideType.High -> R.drawable.ic_tide_high
            TideType.Low -> R.drawable.ic_tide_low
            null -> R.drawable.ic_tide_half
        }
    }
}

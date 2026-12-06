package com.kylecorry.trail_sense.tools.tides.ui.mappers

import android.content.Context
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.views.list.ListItem
import com.kylecorry.andromeda.views.list.ListItemMapper
import com.kylecorry.andromeda.views.list.ResourceListIcon
import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences

class TideListItemMapper(
    private val context: Context,
    private val areHeightsEstimated: () -> Boolean
) : ListItemMapper<Tide> {

    private val formatter = FormatService.getInstance(context)
    private val units = UserPreferences(context).baseDistanceUnits

    override fun map(value: Tide): ListItem {
        return ListItem(
            id = value.time.toInstant().toEpochMilli(),
            icon = ResourceListIcon(
                if (value.isHigh) R.drawable.ic_tide_high else R.drawable.ic_tide_low
            ),
            title = if (value.isHigh) context.getString(R.string.high_tide) else context.getString(R.string.low_tide),
            subtitle = getSubtitle(value.height),
            trailingText = formatter.formatTime(value.time.toLocalTime(), includeSeconds = false)
        ) {
            if (value.height == null || areHeightsEstimated()) {
                Alerts.dialog(
                    context,
                    context.getString(R.string.disclaimer_estimated_tide_title),
                    context.getString(R.string.disclaimer_estimated_tide),
                    cancelText = null
                )
            }
        }
    }

    private fun getSubtitle(height: Float?): String {
        val estimated = context.getString(R.string.estimated)
        if (height == null) {
            return estimated
        }

        val formattedHeight = formatter.formatDistance(Distance.meters(height).convertTo(units), 2, true)
        return if (areHeightsEstimated()) {
            context.getString(R.string.dot_separated_pair, formattedHeight, estimated)
        } else {
            formattedHeight
        }
    }
}

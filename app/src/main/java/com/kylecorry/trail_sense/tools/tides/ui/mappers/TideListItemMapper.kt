package com.kylecorry.trail_sense.tools.tides.ui.mappers

import android.content.Context
import com.kylecorry.andromeda.views.list.ListItem
import com.kylecorry.andromeda.views.list.ListItemMapper
import com.kylecorry.andromeda.views.list.ResourceListIcon
import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.science.oceanography.TideType
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.tools.tides.ui.TideFormatService

class TideListItemMapper(
    private val context: Context,
    private val areHeightsEstimated: () -> Boolean
) : ListItemMapper<Tide> {

    private val formatter = FormatService.getInstance(context)
    private val tideFormatter = TideFormatService(context)

    override fun map(value: Tide): ListItem {
        val type = if (value.isHigh) TideType.High else TideType.Low
        return ListItem(
            id = value.time.toInstant().toEpochMilli(),
            icon = ResourceListIcon(tideFormatter.getTideTypeImage(type)),
            title = tideFormatter.formatTideType(type),
            subtitle = getSubtitle(value.height),
            trailingText = formatter.formatTime(value.time.toLocalTime(), includeSeconds = false)
        )
    }

    private fun getSubtitle(height: Float?): String {
        val estimated = context.getString(R.string.estimated)
        return formatter.join(
            height?.let { tideFormatter.formatHeight(it) },
            estimated.takeIf { height == null || areHeightsEstimated() },
            separator = FormatService.Separator.Dot
        )
    }
}

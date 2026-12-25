package com.kylecorry.trail_sense.tools.tides.ui.mappers

import android.content.Context
import com.kylecorry.andromeda.views.list.ListItem
import com.kylecorry.andromeda.views.list.ListItemMapper
import com.kylecorry.andromeda.views.list.ResourceListIcon
import com.kylecorry.sol.science.oceanography.TideType
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.tools.tides.domain.TideListEntry
import com.kylecorry.trail_sense.tools.tides.ui.TideFormatService

class TideListItemMapper(private val context: Context) : ListItemMapper<TideListEntry> {

    private val formatter = FormatService.getInstance(context)
    private val tideFormatter = TideFormatService(context)

    override fun map(value: TideListEntry): ListItem {
        val tide = value.tide
        val type = if (tide.isHigh) TideType.High else TideType.Low
        return ListItem(
            id = tide.time.toInstant().toEpochMilli(),
            icon = ResourceListIcon(tideFormatter.getTideTypeImage(type)),
            title = tideFormatter.formatTideType(type),
            subtitle = getSubtitle(value),
            trailingText = formatter.formatTime(tide.time.toLocalTime(), includeSeconds = false)
        )
    }

    private fun getSubtitle(entry: TideListEntry): String? {
        return formatter.join(
            entry.tide.height?.let { tideFormatter.formatHeight(it) },
            context.getString(R.string.estimated).takeIf { entry.isEstimated },
            separator = FormatService.Separator.Dot
        ).ifEmpty { null }
    }
}

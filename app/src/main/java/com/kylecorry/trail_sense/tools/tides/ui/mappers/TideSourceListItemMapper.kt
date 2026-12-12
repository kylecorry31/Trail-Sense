package com.kylecorry.trail_sense.tools.tides.ui.mappers

import android.content.Context
import androidx.annotation.DrawableRes
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.views.list.ListIcon
import com.kylecorry.andromeda.views.list.ListItem
import com.kylecorry.andromeda.views.list.ListItemMapper
import com.kylecorry.andromeda.views.list.ListMenuItem
import com.kylecorry.andromeda.views.list.ResourceListIcon
import com.kylecorry.sol.science.oceanography.TideType
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.tools.tides.domain.TideSource

class TideSourceListItemMapper(
    private val context: Context,
    private val actionHandler: (tide: TideSource, action: TideSourceAction) -> Unit
) : ListItemMapper<Pair<TideSource, TideType?>> {

    private val formatter by lazy { FormatService.getInstance(context) }

    override fun map(value: Pair<TideSource, TideType?>): ListItem {
        val source = value.first
        return ListItem(
            source.id,
            getTideTitle(source),
            getDescription(source),
            icon = getIcon(source, value.second),
            menu = if (value.first.isEditable) listOf(
                ListMenuItem(context.getString(R.string.edit)) {
                    actionHandler(
                        source,
                        TideSourceAction.Edit
                    )
                },
                ListMenuItem(
                    if (source.isVisible) context.getString(R.string.hide) else context.getString(
                        R.string.show
                    )
                ) { actionHandler(source, TideSourceAction.ToggleVisibility) },
                ListMenuItem(context.getString(R.string.delete)) {
                    actionHandler(
                        source,
                        TideSourceAction.Delete
                    )
                },
            ) else emptyList()
        ) {
            actionHandler(source, TideSourceAction.Select)
        }

    }

    private fun getIcon(tide: TideSource, type: TideType?): ListIcon {
        return ResourceListIcon(
            if (tide.isVisible) getTideIcon(type) else R.drawable.ic_not_visible,
            if (tide.isVisible) null else Resources.androidTextColorSecondary(context)
        )
    }

    @DrawableRes
    private fun getTideIcon(tide: TideType?): Int {
        return when (tide) {
            TideType.High -> R.drawable.ic_tide_high
            TideType.Low -> R.drawable.ic_tide_low
            null -> R.drawable.ic_tide_half
        }
    }

    private fun getDescription(tide: TideSource): String {
        if (tide.usesHarmonics) {
            return context.getString(R.string.tide_model_auto)
        }

        return context.resources.getQuantityString(
            R.plurals.tides_entered_count,
            tide.tides.size,
            tide.tides.size
        )
    }

    private fun getTideTitle(tide: TideSource): String {
        val location = tide.location
        return tide.name
            ?: if (location != null) formatter.formatLocation(location) else context.getString(
                android.R.string.untitled
            )
    }

}

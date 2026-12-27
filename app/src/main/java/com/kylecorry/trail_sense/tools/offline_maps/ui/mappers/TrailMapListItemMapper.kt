package com.kylecorry.trail_sense.tools.offline_maps.ui.mappers

import android.content.Context
import androidx.core.text.buildSpannedString
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.views.list.ListItem
import com.kylecorry.andromeda.views.list.ListItemMapper
import com.kylecorry.andromeda.views.list.ListItemTag
import com.kylecorry.andromeda.views.list.ListMenuItem
import com.kylecorry.andromeda.views.list.ResourceListIcon
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.CustomUiUtils.getPrimaryColor
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.colors.AppColor
import com.kylecorry.trail_sense.shared.text.appendHiddenIndicator
import com.kylecorry.trail_sense.tools.offline_maps.domain.OfflineMapState
import com.kylecorry.trail_sense.tools.offline_maps.domain.getFileSize
import com.kylecorry.trail_sense.tools.offline_maps.domain.isExternal
import com.kylecorry.trail_sense.tools.offline_maps.domain.trail_maps.TrailMap

class TrailMapListItemMapper(
    private val location: () -> Coordinate,
    private val context: Context,
    private val actionHandler: (TrailMap, TrailMapAction) -> Unit
) : ListItemMapper<TrailMap> {

    private val formatter = getAppService<FormatService>()

    override fun map(value: TrailMap): ListItem {
        return ListItem(
            value.id + 10000,
            value.name,
            icon = ResourceListIcon(R.drawable.maps, AppColor.Gray.color, size = 48f, foregroundSize = 24f),
            subtitle = buildSpannedString {
                if (!value.visible) {
                    appendHiddenIndicator(context)
                }
                append(
                    formatter.join(
                        formatter.formatDate(value.createdOn.toZonedDateTime(), includeWeekDay = false),
                        formatter.formatFileSize(value.getFileSize()),
                        separator = FormatService.Separator.Dot
                    )
                )
            },
            tags = getTags(value),
            menu = getMenu(value)
        ) {
            actionHandler(value, TrailMapAction.View)
        }
    }

    private fun getTags(value: TrailMap): List<ListItemTag> {
        val onMap = value.bounds?.contains(location()) ?: false
        return listOfNotNull(
            if (onMap) {
                ListItemTag(
                    context.getString(R.string.on_map),
                    null,
                    Resources.getPrimaryColor(context)
                )
            } else {
                null
            },
            ListItemTag(
                context.getString(R.string.map_type_trail),
                null,
                Resources.androidTextColorSecondary(context)
            ),
            if (value.state == OfflineMapState.Draft) {
                ListItemTag(
                    context.getString(R.string.draft),
                    null,
                    AppColor.Yellow.color
                )
            } else {
                null
            },
            if (value.isExternal()) {
                ListItemTag(
                    context.getString(R.string.map_external),
                    null,
                    Resources.androidTextColorSecondary(context)
                )
            } else {
                null
            },
            if (!value.isAvailable) {
                ListItemTag(
                    context.getString(R.string.map_file_missing),
                    null,
                    AppColor.Red.color
                )
            } else {
                null
            }
        )
    }

    private fun getMenu(value: TrailMap): List<ListMenuItem> {
        return listOfNotNull(
            ListMenuItem(context.getString(R.string.rename)) {
                actionHandler(value, TrailMapAction.Rename)
            },
            ListMenuItem(context.getString(if (value.visible) R.string.hide else R.string.show)) {
                actionHandler(value, TrailMapAction.ToggleVisibility)
            },
            ListMenuItem(context.getString(R.string.attribution)) {
                actionHandler(value, TrailMapAction.EditAttribution)
            },
            ListMenuItem(context.getString(R.string.move_to)) {
                actionHandler(value, TrailMapAction.Move)
            },
            if (!value.isExternal() && value.isAvailable) {
                ListMenuItem(context.getString(R.string.export)) {
                    actionHandler(value, TrailMapAction.Export)
                }
            } else {
                null
            },
            if (value.isExternal() && value.isAvailable) {
                ListMenuItem(context.getString(R.string.copy_to_trail_sense)) {
                    actionHandler(value, TrailMapAction.CopyToAppStorage)
                }
            } else {
                null
            },
            ListMenuItem(context.getString(R.string.delete)) {
                actionHandler(value, TrailMapAction.Delete)
            },
        )
    }
}

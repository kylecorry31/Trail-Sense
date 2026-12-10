package com.kylecorry.trail_sense.tools.packs.ui.mappers

import android.content.Context
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.views.list.ListItem
import com.kylecorry.andromeda.views.list.ListItemMapper
import com.kylecorry.andromeda.views.list.ListMenuItem
import com.kylecorry.andromeda.views.list.ResourceListIcon
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.tools.packs.domain.Pack

enum class PackAction {
    Rename,
    Copy,
    Export,
    Delete,
    Open,
    ClearAmounts
}


class PackListItemMapper(
    private val context: Context,
    private val actionHandler: (Pack, PackAction) -> Unit
) : ListItemMapper<Pack> {
    override fun map(value: Pack): ListItem {
        return ListItem(
            value.id,
            value.name,
            icon = ResourceListIcon(
                R.drawable.ic_tool_pack,
                tint = Resources.androidTextColorSecondary(context)
            ),
            menu = listOf(
                ListMenuItem(context.getString(R.string.rename)) {
                    actionHandler(
                        value,
                        PackAction.Rename
                    )
                },
                ListMenuItem(context.getString(androidx.preference.R.string.copy)) {
                    actionHandler(
                        value,
                        PackAction.Copy
                    )
                },
                ListMenuItem(context.getString(R.string.export)) {
                    actionHandler(
                        value,
                        PackAction.Export
                    )
                },
                ListMenuItem(context.getString(R.string.delete)) {
                    actionHandler(
                        value,
                        PackAction.Delete
                    )
                },
                ListMenuItem(context.getString(R.string.clear_amounts)) {
                    actionHandler(
                        value,
                        PackAction.ClearAmounts
                    )
                },
            )
        ) {
            actionHandler(value, PackAction.Open)
        }
    }
}

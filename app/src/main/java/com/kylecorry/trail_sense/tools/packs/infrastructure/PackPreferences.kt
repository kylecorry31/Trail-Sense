package com.kylecorry.trail_sense.tools.packs.infrastructure

import android.content.Context
import com.kylecorry.andromeda.preferences.IntEnumPreference
import com.kylecorry.andromeda.preferences.StringEnumPreference
import com.kylecorry.sol.units.WeightUnits
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.settings.infrastructure.PreferenceRepo
import com.kylecorry.trail_sense.tools.packs.domain.ItemCategory
import com.kylecorry.trail_sense.tools.packs.domain.sort.PackItemSortMethod

class PackPreferences(context: Context) : PreferenceRepo(context) {

    var packSort by StringEnumPreference(
        cache,
        context.getString(R.string.pref_pack_item_sort),
        PackItemSortMethod.entries.associateBy { it.id },
        PackItemSortMethod.Category
    )

    var lastItemCategory by IntEnumPreference(
        cache,
        "cache_packing_lists_last_category",
        ItemCategory.entries.associateBy { it.id },
        ItemCategory.Other
    )

    var lastItemWeightUnit by IntEnumPreference<WeightUnits?>(
        cache,
        "cache_packing_lists_last_weight_unit",
        WeightUnits.entries.associateBy { it.id },
        null
    )

}

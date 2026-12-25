package com.kylecorry.trail_sense.tools.packs.ui

import com.kylecorry.sol.units.Weight
import com.kylecorry.sol.units.WeightUnits
import com.kylecorry.trail_sense.tools.packs.domain.Pack
import com.kylecorry.trail_sense.tools.packs.domain.PackItem
import com.kylecorry.trail_sense.tools.packs.domain.PackService
import com.kylecorry.trail_sense.tools.packs.domain.sort.PackItemSortMethod
import kotlin.math.floor

data class PackItemListSettings(val sort: PackItemSortMethod, val weightUnits: WeightUnits)

sealed interface PackItemListScreen {
    data object Loading : PackItemListScreen

    data class Ready(
        val pack: Pack,
        val items: List<PackItem>,
        val packedWeight: Weight?,
        val percentPacked: Float
    ) : PackItemListScreen

    companion object {
        /**
         * @param pack the pack, or null if it is still loading
         * @param items the items in the pack, or null if they are still loading
         */
        fun from(pack: Pack?, items: List<PackItem>?, settings: PackItemListSettings): PackItemListScreen {
            if (pack == null || items == null) {
                return Loading
            }
            val service = PackService()
            return Ready(
                pack,
                settings.sort.sort.sort(items),
                service.getPackWeight(items, settings.weightUnits),
                floor(service.getPercentPacked(items))
            )
        }
    }
}

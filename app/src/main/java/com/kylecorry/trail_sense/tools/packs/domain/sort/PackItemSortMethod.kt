package com.kylecorry.trail_sense.tools.packs.domain.sort

enum class PackItemSortMethod(val id: String, val sort: IPackItemSort) {
    Category("category", CategoryPackItemSort()),
    PercentPackedAscending("percent_asc", PackedPercentPackItemSort(true)),
    PercentPackedDescending("percent_desc", PackedPercentPackItemSort(false)),
    WeightAscending("weight_asc", WeightPackItemSort(true)),
    WeightDescending("weight_desc", WeightPackItemSort(false))
}

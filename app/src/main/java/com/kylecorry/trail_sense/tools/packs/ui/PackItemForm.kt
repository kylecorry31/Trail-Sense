package com.kylecorry.trail_sense.tools.packs.ui

import com.kylecorry.luna.text.toDoubleCompat
import com.kylecorry.sol.units.Weight
import com.kylecorry.trail_sense.tools.packs.domain.ItemCategory
import com.kylecorry.trail_sense.tools.packs.domain.PackItem

data class PackItemForm(
    val name: String,
    val amount: String,
    val desiredAmount: String,
    val category: ItemCategory,
    val weight: Weight?,
    val isOptional: Boolean
) {
    fun toItem(packId: Long, editing: PackItem?): PackItem {
        return PackItem(
            editing?.id ?: 0,
            packId,
            name,
            category,
            amount.toDoubleCompat() ?: 0.0,
            desiredAmount.toDoubleCompat() ?: 0.0,
            weight,
            isOptional
        )
    }

    fun hasChanges(editing: PackItem?, defaultCategory: ItemCategory): Boolean {
        if (editing != null) {
            return toItem(editing.packId, editing) != editing
        }
        val isBlank = name.isBlank() && amount.isBlank() && desiredAmount.isBlank() &&
                weight == null && category == defaultCategory
        return !isBlank
    }
}

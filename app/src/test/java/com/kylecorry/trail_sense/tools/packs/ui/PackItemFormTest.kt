package com.kylecorry.trail_sense.tools.packs.ui

import com.kylecorry.sol.units.Weight
import com.kylecorry.sol.units.WeightUnits
import com.kylecorry.trail_sense.tools.packs.domain.ItemCategory
import com.kylecorry.trail_sense.tools.packs.domain.PackItem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PackItemFormTest {

    private val blank = PackItemForm("", "", "", ItemCategory.Food, null, false)
    private val weight = Weight.from(2f, WeightUnits.Pounds)
    private val item = PackItem(3, 1, "Item", ItemCategory.Tools, 1.0, 2.5, weight, true)
    private val filled = PackItemForm("Item", "1", "2.5", ItemCategory.Tools, weight, true)

    @Test
    fun `creates a new item`() {
        assertEquals(item.copy(id = 0), filled.toItem(1, null))
        assertEquals(PackItem(0, 1, "", ItemCategory.Food), blank.toItem(1, null))
    }

    @Test
    fun `keeps the ID of the edited item`() {
        assertEquals(item.copy(name = "New"), filled.copy(name = "New").toItem(1, item))
    }

    @Test
    fun `a blank new item has no changes`() {
        assertFalse(blank.hasChanges(null, ItemCategory.Food))
        assertFalse(blank.copy(isOptional = true).hasChanges(null, ItemCategory.Food))
    }

    @Test
    fun `a new item has changes when anything is entered`() {
        assertTrue(blank.hasChanges(null, ItemCategory.Other))
        assertTrue(blank.copy(name = "A").hasChanges(null, ItemCategory.Food))
        assertTrue(blank.copy(amount = "0").hasChanges(null, ItemCategory.Food))
        assertTrue(blank.copy(desiredAmount = "0").hasChanges(null, ItemCategory.Food))
        assertTrue(blank.copy(weight = weight).hasChanges(null, ItemCategory.Food))
    }

    @Test
    fun `an edited item has changes when it differs`() {
        assertFalse(filled.hasChanges(item, ItemCategory.Food))
        assertFalse(filled.copy(amount = "1.0").hasChanges(item, ItemCategory.Food))
        assertTrue(filled.copy(isOptional = false).hasChanges(item, ItemCategory.Food))
        assertTrue(filled.copy(amount = "").hasChanges(item, ItemCategory.Food))
    }
}

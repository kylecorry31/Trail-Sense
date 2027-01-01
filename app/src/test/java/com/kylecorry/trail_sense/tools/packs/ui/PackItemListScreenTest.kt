package com.kylecorry.trail_sense.tools.packs.ui

import com.kylecorry.sol.units.Weight
import com.kylecorry.sol.units.WeightUnits
import com.kylecorry.trail_sense.tools.packs.domain.ItemCategory
import com.kylecorry.trail_sense.tools.packs.domain.Pack
import com.kylecorry.trail_sense.tools.packs.domain.PackItem
import com.kylecorry.trail_sense.tools.packs.domain.sort.PackItemSortMethod
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PackItemListScreenTest {

    private val pack = Pack(1, "Pack")
    private val settings = PackItemListSettings(PackItemSortMethod.WeightDescending, WeightUnits.Grams)
    private val light = PackItem(1, 1, "Light", ItemCategory.Food, 1.0, 3.0, Weight.from(1f, WeightUnits.Grams))
    private val heavy = PackItem(2, 1, "Heavy", ItemCategory.Food, 2.0, 2.0, Weight.from(1f, WeightUnits.Kilograms))

    @Test
    fun `shows loading until the pack and items are known`() {
        assertEquals(PackItemListScreen.Loading, PackItemListScreen.from(null, emptyList(), settings))
        assertEquals(PackItemListScreen.Loading, PackItemListScreen.from(pack, null, settings))
    }

    @Test
    fun `shows an empty pack`() {
        val screen = getScreen(emptyList())

        assertEquals(emptyList<PackItem>(), screen.items)
        assertNull(screen.packedWeight)
        assertEquals(100f, screen.percentPacked)
    }

    @Test
    fun `uses the selected sort`() {
        assertEquals(listOf(heavy, light), getScreen(listOf(light, heavy)).items)

        val ascending = settings.copy(sort = PackItemSortMethod.WeightAscending)
        assertEquals(listOf(light, heavy), getScreen(listOf(heavy, light), ascending).items)
    }

    @Test
    fun `totals the packed items`() {
        val screen = getScreen(listOf(light, heavy))

        assertEquals(WeightUnits.Grams, screen.packedWeight?.units)
        assertEquals(2001f, screen.packedWeight?.value ?: 0f, 0.01f)
        assertEquals(66f, screen.percentPacked)
    }

    private fun getScreen(items: List<PackItem>, settings: PackItemListSettings = this.settings) =
        PackItemListScreen.from(pack, items, settings) as PackItemListScreen.Ready
}

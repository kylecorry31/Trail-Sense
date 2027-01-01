package com.kylecorry.trail_sense.tools.packs.domain

import com.kylecorry.sol.units.Weight
import com.kylecorry.sol.units.WeightUnits
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PackServiceTest {

    private val service = PackService()

    private fun item(
        amount: Double,
        desired: Double = 1.0,
        optional: Boolean = false,
        weight: Weight? = null
    ) = PackItem(0, 0, "", ItemCategory.Other, amount, desired, weight, optional)

    @Test
    fun `an empty pack is complete`() {
        assertTrue(service.isFullyPacked(emptyList()))
        assertEquals(100f, service.getPercentPacked(emptyList()))
    }

    @Test
    fun `missing optional gear does not prevent completion`() {
        val pack = listOf(item(1.0), item(0.0, optional = true))

        assertTrue(service.isFullyPacked(pack))
        assertEquals(100f, service.getPercentPacked(pack))
    }

    @Test
    fun `extra gear cannot make up for a different item being half packed`() {
        val pack = listOf(item(2.0, desired = 1.0), item(4.0, desired = 8.0))

        assertFalse(service.isFullyPacked(pack))
        assertEquals(75f, service.getPercentPacked(pack))
    }

    @Test
    fun `packed optional gear adds weight even when other weights are unknown`() {
        val pack = listOf(
            item(2.0, weight = Weight.from(3f, WeightUnits.Pounds)),
            item(0.5, optional = true, weight = Weight.from(2f, WeightUnits.Kilograms)),
            item(1.0)
        )

        val weight = service.getPackWeight(pack, WeightUnits.Grams)

        assertEquals(WeightUnits.Grams, weight?.units)
        assertEquals(3721.552f, weight!!.value, 0.001f)
    }

    @Test
    fun `a pack with no known weights has unknown weight`() {
        assertNull(service.getPackWeight(listOf(item(1.0)), WeightUnits.Grams))
    }

    @Test
    fun `a weighed item left at home contributes zero weight`() {
        val pack = listOf(item(0.0, weight = Weight.from(1f, WeightUnits.Pounds)))

        assertEquals(Weight.from(0f, WeightUnits.Grams), service.getPackWeight(pack, WeightUnits.Grams))
    }
}

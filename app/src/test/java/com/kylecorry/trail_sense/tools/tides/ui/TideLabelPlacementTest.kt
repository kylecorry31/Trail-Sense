package com.kylecorry.trail_sense.tools.tides.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

internal class TideLabelPlacementTest {

    @Test
    fun centersLabels() {
        assertEquals(listOf(20f, 70f), getLefts(listOf(30f, 80f)))
    }

    @Test
    fun keepsLabelsInside() {
        assertEquals(listOf(0f, 80f), getLefts(listOf(1f, 99f)))
    }

    @Test
    fun separatesOverlappingLabels() {
        assertEquals(listOf(0f, 25f), getLefts(listOf(2f, 20f)))
        assertEquals(listOf(55f, 80f), getLefts(listOf(80f, 98f)))
    }

    @Test
    fun handlesNoLabels() {
        assertEquals(emptyList<Float>(), getLefts(emptyList()))
    }

    private fun getLefts(centers: List<Float>): List<Float> {
        return TideLabelPlacement.getLefts(centers, centers.map { 20f }, 0f, 100f, 5f)
    }
}

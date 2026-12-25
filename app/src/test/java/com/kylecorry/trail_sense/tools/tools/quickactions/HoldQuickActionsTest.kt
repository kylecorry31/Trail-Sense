package com.kylecorry.trail_sense.tools.tools.quickactions

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

class HoldQuickActionsTest {

    @ParameterizedTest
    @MethodSource("provideActions")
    fun selectActions(picks: List<Int>, openToolActions: List<Int>, expected: List<Int>) {
        assertEquals(expected, HoldQuickActions.selectActions(picks, openToolActions))
    }

    companion object {
        @JvmStatic
        fun provideActions(): List<Arguments> {
            return listOf(
                // No action for the open tool
                Arguments.of(listOf(1, 2, 3), emptyList<Int>(), listOf(1, 2, 3)),
                // Replaces the third pick
                Arguments.of(listOf(1, 2, 3), listOf(4), listOf(1, 2, 4)),
                // Already one of the first two
                Arguments.of(listOf(1, 2, 3), listOf(2), listOf(1, 2, 3)),
                // The first action that isn't already in the list
                Arguments.of(listOf(1, 2, 3), listOf(1, 5, 6), listOf(1, 2, 5)),
                // Fewer picks
                Arguments.of(listOf(1), listOf(4), listOf(1, 4)),
                Arguments.of(listOf(1), emptyList<Int>(), listOf(1)),
                Arguments.of(emptyList<Int>(), listOf(4), listOf(4)),
                Arguments.of(emptyList<Int>(), emptyList<Int>(), emptyList<Int>())
            )
        }
    }
}

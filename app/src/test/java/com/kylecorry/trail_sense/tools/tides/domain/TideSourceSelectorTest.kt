package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.sol.units.Coordinate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

internal class TideSourceSelectorTest {

    @ParameterizedTest
    @MethodSource("selections")
    fun select(
        sources: List<TideSource>,
        lastId: Long?,
        useLast: Boolean,
        showNearest: Boolean,
        expected: Long?
    ) {
        val selected = TideSourceSelector.select(sources, lastId, useLast, showNearest, Coordinate.zero)

        assertEquals(expected, selected?.id)
    }

    companion object {
        private val nearby = source(-1, TideEstimator.Model())
        private val close = source(1, TideEstimator.Clock(Coordinate(0.1, 0.0)))
        private val closer = source(2, TideEstimator.Clock(Coordinate(0.05, 0.0)))
        private val far = source(3, TideEstimator.Clock(Coordinate(10.0, 0.0)))
        private val unlocated = source(4, TideEstimator.Clock())
        private val all = listOf(nearby, close, closer, far, unlocated)

        private fun source(id: Long, estimator: TideEstimator): TideSource {
            return TideSource(id, emptyList(), estimator = estimator)
        }

        @JvmStatic
        fun selections() = listOf(
            // Last tide only
            Arguments.of(all, 3L, true, false, 3L),
            Arguments.of(all, null, true, false, -1L),
            Arguments.of(all, 100L, true, false, -1L),
            // Last tide, then closest
            Arguments.of(all, 3L, true, true, 3L),
            Arguments.of(all, null, true, true, 2L),
            // Closest only
            Arguments.of(all, 3L, false, false, 2L),
            Arguments.of(all, 3L, false, true, 2L),
            // Closest is too far away
            Arguments.of(listOf(nearby, far), null, false, false, -1L),
            Arguments.of(listOf(far), null, false, false, 3L),
            // Nothing has a location
            Arguments.of(listOf(unlocated, nearby), 4L, false, false, -1L),
            Arguments.of(listOf(far, unlocated), 4L, false, false, 3L),
            Arguments.of(listOf(unlocated), 4L, false, false, 4L),
            // Fallbacks without the built in tide
            Arguments.of(listOf(unlocated, far), 3L, false, false, 3L),
            Arguments.of(listOf(unlocated, source(5, TideEstimator.Clock())), 5L, false, false, 5L),
            Arguments.of(listOf(unlocated), null, true, false, 4L),
            Arguments.of(emptyList<TideSource>(), 1L, true, true, null)
        )
    }
}

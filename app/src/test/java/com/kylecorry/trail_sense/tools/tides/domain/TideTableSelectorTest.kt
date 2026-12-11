package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.tools.tides.domain.waterlevel.TideEstimator
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import java.util.stream.Stream

internal class TideTableSelectorTest {

    @ParameterizedTest
    @MethodSource("provideSelections")
    fun select(
        tables: List<TideTable>,
        preferredId: Long?,
        location: Coordinate?,
        expectedId: Long?
    ) {
        val actual = TideTableSelector.select(tables, preferredId, location)

        assertEquals(expectedId, actual?.id)
    }

    companion object {
        private val nearby = TideTable(
            -1,
            emptyList(),
            estimator = TideEstimator.TideModel,
            isEditable = false
        )
        private val close = table(1, Coordinate(0.1, 0.0))
        private val closer = table(2, Coordinate(0.05, 0.0))
        private val far = table(3, Coordinate(1.0, 0.0))
        private val noLocation = table(4, null)
        private val all = listOf(nearby, close, closer, far, noLocation)

        @JvmStatic
        fun provideSelections(): Stream<Arguments> {
            return Stream.of(
                Arguments.of(all, 3L, null, 3L),
                Arguments.of(all, 3L, Coordinate.zero, 3L),
                Arguments.of(all, null, null, -1L),
                Arguments.of(all, 99L, null, -1L),
                Arguments.of(all, null, Coordinate.zero, 2L),
                Arguments.of(all, 99L, Coordinate.zero, 2L),
                Arguments.of(listOf(nearby, far, noLocation), null, Coordinate.zero, -1L),
                Arguments.of(listOf(nearby, noLocation), null, Coordinate.zero, -1L),
                Arguments.of(listOf(close), null, Coordinate.zero, 1L),
                Arguments.of(emptyList<TideTable>(), null, Coordinate.zero, null),
            )
        }

        private fun table(id: Long, location: Coordinate?): TideTable {
            return TideTable(id, emptyList(), location = location)
        }
    }
}

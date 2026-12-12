package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.DistanceUnits
import com.kylecorry.trail_sense.tools.tides.domain.waterlevel.TideEstimator
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import java.time.Duration
import java.time.ZonedDateTime

internal class TideFormTest {

    @ParameterizedTest
    @MethodSource("missingFields")
    fun getMissingFields(form: TideForm, expected: List<TideFormField>) {
        assertEquals(expected, form.getMissingFields())
    }

    @ParameterizedTest
    @MethodSource("savedTables")
    fun toTideTable(
        form: TideForm,
        estimator: TideEstimator,
        interval: Duration?,
        isUtc: Boolean,
        isSemidiurnal: Boolean
    ) {
        val table = form.toTideTable(1, isVisible = false, isModelSemidiurnal = false)

        assertEquals(estimator, table.estimator)
        assertEquals(interval, table.lunitidalInterval)
        assertEquals(isUtc, table.lunitidalIntervalIsUtc)
        assertEquals(isSemidiurnal, table.isSemidiurnal)
    }

    @Test
    fun toTideTableSkipsEntriesWithoutATime() {
        val form = TideForm(entries = listOf(high, untimed, low))

        val table = form.toTideTable(1, isVisible = true, isModelSemidiurnal = true)

        assertEquals(listOf(Tide(time, true, null), Tide(time, false, null)), table.tides)
    }

    @ParameterizedTest
    @MethodSource("loadedTables")
    fun from(table: TideTable, method: TideMethod, source: LunitidalIntervalSource) {
        val form = TideForm.from(table, DistanceUnits.Meters)

        assertEquals(method, form.method)
        assertEquals(source, form.intervalSource)
    }

    companion object {
        private val time = ZonedDateTime.parse("2024-06-20T02:14:00Z")
        private val high = TideFormEntry(true, time, null)
        private val low = TideFormEntry(false, time, null)
        private val untimed = TideFormEntry(true, null, null)
        private val interval = Duration.ofHours(3)
        private val location = Coordinate(1.0, 2.0)

        private val model = TideForm(TideMethod.TideModel)
        private val clock = TideForm(TideMethod.TideClock)
        private val automatic = TideForm(TideMethod.LunitidalInterval, LunitidalIntervalSource.Automatic)
        private val local = TideForm(TideMethod.LunitidalInterval, LunitidalIntervalSource.Local)
        private val utc = TideForm(TideMethod.LunitidalInterval, LunitidalIntervalSource.Utc)

        @JvmStatic
        fun missingFields() = listOf(
            Arguments.of(model, listOf(TideFormField.Location)),
            Arguments.of(model.copy(location = location), emptyList<TideFormField>()),
            Arguments.of(clock, listOf(TideFormField.TideTimes)),
            Arguments.of(clock.copy(entries = listOf(untimed)), listOf(TideFormField.TideTimes)),
            Arguments.of(clock.copy(entries = listOf(low)), emptyList<TideFormField>()),
            Arguments.of(automatic.copy(entries = listOf(low)), listOf(TideFormField.TideTimes)),
            Arguments.of(automatic.copy(entries = listOf(high)), emptyList<TideFormField>()),
            Arguments.of(local, listOf(TideFormField.Interval, TideFormField.Location)),
            Arguments.of(local.copy(interval = interval, location = location), emptyList<TideFormField>()),
            Arguments.of(utc, listOf(TideFormField.Interval)),
            Arguments.of(utc.copy(interval = interval.negated()), emptyList<TideFormField>())
        )

        @JvmStatic
        fun savedTables() = listOf(
            Arguments.of(model.copy(interval = interval), TideEstimator.TideModel, null, false, false),
            Arguments.of(clock.copy(interval = interval), TideEstimator.Clock, null, false, true),
            Arguments.of(clock.copy(isSemidiurnal = false), TideEstimator.Clock, null, false, false),
            Arguments.of(
                automatic.copy(interval = interval, isSemidiurnal = false),
                TideEstimator.LunitidalInterval,
                null,
                false,
                true
            ),
            Arguments.of(local.copy(interval = interval), TideEstimator.LunitidalInterval, interval, false, true),
            Arguments.of(utc.copy(interval = interval), TideEstimator.LunitidalInterval, interval, true, true)
        )

        @JvmStatic
        fun loadedTables(): List<Arguments> {
            val table = TideTable(1, listOf(Tide(time, true, 1f)), estimator = TideEstimator.LunitidalInterval)
            val automaticSource = LunitidalIntervalSource.Automatic
            return listOf(
                Arguments.of(table.copy(estimator = TideEstimator.TideModel), TideMethod.TideModel, automaticSource),
                Arguments.of(table.copy(estimator = TideEstimator.Clock), TideMethod.TideClock, automaticSource),
                Arguments.of(table, TideMethod.LunitidalInterval, automaticSource),
                Arguments.of(table.copy(isSemidiurnal = false), TideMethod.TideClock, automaticSource),
                Arguments.of(
                    table.copy(tides = emptyList(), isSemidiurnal = false, lunitidalInterval = interval),
                    TideMethod.LunitidalInterval,
                    LunitidalIntervalSource.Local
                ),
                Arguments.of(
                    table.copy(lunitidalInterval = interval, lunitidalIntervalIsUtc = true),
                    TideMethod.LunitidalInterval,
                    LunitidalIntervalSource.Utc
                )
            )
        }
    }
}
